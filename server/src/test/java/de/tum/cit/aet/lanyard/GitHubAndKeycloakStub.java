package de.tum.cit.aet.lanyard;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

public final class GitHubAndKeycloakStub {

    public static final Instant NOW = Instant.parse("2026-11-28T12:00:00Z");

    private final HttpServer server;

    private final JsonMapper json = JsonMapper.shared();

    final List<Call> calls = new CopyOnWriteArrayList<>();

    final Map<String, Map<String, Object>> teams = new ConcurrentHashMap<>();

    final Set<String> activeUsers = ConcurrentHashMap.newKeySet();

    final Set<String> owners = ConcurrentHashMap.newKeySet();

    final Set<String> joinedTeams = ConcurrentHashMap.newKeySet();

    final Map<Long, JsonNode> invitations = new ConcurrentHashMap<>();

    final Set<Long> failedInvitations = ConcurrentHashMap.newKeySet();

    final AtomicLong ids = new AtomicLong(100);

    /** Enforcement (spec 010): parent team IDs by slug, team roles and direct collaborators by repository name. */
    final Map<String, Long> teamParents = new ConcurrentHashMap<>();

    final Map<String, Map<String, String>> repoTeams = new ConcurrentHashMap<>();

    final Map<String, Map<String, String>> collaborators = new ConcurrentHashMap<>();

    final Map<String, Map<Long, String>> repoInvitations = new ConcurrentHashMap<>();

    final Set<String> outsideCollaborators = ConcurrentHashMap.newKeySet();

    volatile String basePermission;

    volatile String nonce;

    volatile String subjectOverride;

    volatile boolean signedOut;

    volatile boolean suspended;

    volatile String userToken = "valid-user-token";

    volatile long githubUser = 8;

    volatile String repositorySelection = "all";

    /** Extra repositories the installation can reach, for the load check of spec 010 SC-004. */
    volatile int loadRepositories;

    volatile boolean revoked;

    volatile boolean outage;

    /** One-shot answers keyed by "METHOD path", for rate limits and refusals. */
    final Map<String, Scripted> scripted = new ConcurrentHashMap<>();

    record Call(String method, String uri, String authorization, JsonNode body) {
    }

    record Scripted(int status, Map<String, String> headers, Object body) {
    }

    GitHubAndKeycloakStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/", this::route);
            server.start();
        }
        catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    String issuer() {
        return url() + "/realms/lanyard";
    }

    void reset() {
        calls.clear();
        teams.clear();
        teamParents.clear();
        repoTeams.clear();
        collaborators.clear();
        repoInvitations.clear();
        outsideCollaborators.clear();
        basePermission = null;
        activeUsers.clear();
        owners.clear();
        joinedTeams.clear();
        invitations.clear();
        failedInvitations.clear();
        scripted.clear();
        nonce = null;
        subjectOverride = null;
        signedOut = false;
        suspended = false;
        revoked = false;
        outage = false;
        repositorySelection = "all";
        loadRepositories = 0;
        githubUser = 8;
    }

    static String subject(String tumId) {
        return "test-subject-" + tumId.strip().toLowerCase(Locale.ROOT);
    }

    String jwt(String tumId, boolean admin, Instant expiration, String audience, String issuer, String nonce) {
        try {
            var claims = new JWTClaimsSet.Builder().issuer(issuer)
                    .subject(subjectOverride == null ? subject(tumId) : subjectOverride).audience(audience)
                    .issueTime(Date.from(NOW.minusSeconds(60))).expirationTime(Date.from(expiration))
                    .claim("typ", nonce == null ? "Bearer" : "ID").claim("preferred_username", tumId)
                    .claim("name", "Test " + tumId.trim())
                    .claim("email", tumId.trim().toLowerCase(Locale.ROOT) + "@example.test").claim("resource_access",
                            Map.of("lanyard", Map.of("roles", admin ? List.of("lanyard-admin") : List.of())));
            if (nonce != null) {
                claims.claim("nonce", nonce);
            }
            var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims.build());
            token.sign(new RSASSASigner(TestConfigurationValues.privateKey()));
            return token.serialize();
        }
        catch (JOSEException error) {
            throw new IllegalStateException(error);
        }
    }

    private void route(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            byte[] bytes = exchange.getRequestBody().readAllBytes();
            JsonNode body = bytes.length == 0 || bytes[0] != '{' ? json.nullNode() : json.readTree(bytes);
            calls.add(new Call(method, exchange.getRequestURI().toString(),
                    exchange.getRequestHeaders().getFirst("Authorization"), body));
            Scripted answer = scripted.remove(method + " " + path);
            if (answer != null) {
                answer.headers().forEach(exchange.getResponseHeaders()::set);
                reply(exchange, answer.status(), answer.body());
                return;
            }
            if (path.endsWith("/certs")) {
                reply(exchange, 200, Map.of("keys", List.of(
                        new RSAKey.Builder(TestConfigurationValues.publicKey()).keyID("test").build().toJSONObject())));
                return;
            }
            if (path.endsWith("/openid-connect/logout") && method.equals("POST")) {
                String form = new String(bytes, StandardCharsets.UTF_8);
                signedOut = form.contains("refresh_token=rotated-refresh")
                        && exchange.getRequestHeaders().getFirst("Authorization").startsWith("Basic ");
                reply(exchange, signedOut ? 204 : 400, null);
                return;
            }
            if (path.endsWith("/openid-connect/token")) {
                String form = new String(bytes, StandardCharsets.UTF_8);
                if (form.contains("refresh_token=unavailable")) {
                    reply(exchange, 503, Map.of("error", "temporarily_unavailable"));
                    return;
                }
                if (form.contains("refresh_token=dead") || form.contains("code=rejected")) {
                    reply(exchange, 400, Map.of("error", "invalid_grant"));
                    return;
                }
                Instant end = NOW.plusSeconds(300);
                var reply = new LinkedHashMap<String, String>();
                reply.put("access_token", jwt(" TUM-STUDENT ", !form.contains("grant_type=refresh_token"), end,
                        "lanyard", issuer(), null));
                reply.put("id_token",
                        jwt(" TUM-STUDENT ", false, end, "lanyard", issuer(), nonce == null ? "other" : nonce));
                reply.put("refresh_token", "rotated-refresh");
                reply(exchange, 200, reply);
                return;
            }
            if (path.equals("/login/oauth/access_token")) {
                reply(exchange, 200, Map.of("access_token", userToken));
                return;
            }
            if (path.equals("/user")) {
                reply(exchange, 200, Map.of("id", githubUser, "login", "github-" + githubUser));
                return;
            }
            if (path.equals("/applications/test-app/token")) {
                revoked = true;
                reply(exchange, 204, null);
                return;
            }
            if (outage) {
                reply(exchange, 503, Map.of("message", "simulated outage"));
                return;
            }
            if (path.matches("/orgs/[a-z-]+")) {
                reply(exchange, 200, Map.of("id", 1000, "login", "sandbox"));
                return;
            }
            if (path.equals("/orgs/sandbox/installation") || path.equals("/app/installations/5000")) {
                var installation = new HashMap<String, Object>();
                installation.put("id", 5000);
                installation.put("account", Map.of("id", 1000, "type", "Organization", "login", "sandbox"));
                installation.put("permissions",
                        Map.of("members", "write", "administration", "write", "metadata", "read"));
                installation.put("repository_selection", repositorySelection);
                installation.put("suspended_at", suspended ? NOW.toString() : null);
                reply(exchange, 200, installation);
                return;
            }
            if (path.endsWith("/access_tokens")) {
                reply(exchange, 201,
                        Map.of("token", "installation-token", "expires_at", NOW.plusSeconds(7200).toString()));
                return;
            }
            if (enforcement(exchange, method, path)) {
                return;
            }
            if (path.equals("/installation/repositories")) {
                boolean next = exchange.getRequestURI().getQuery().contains("page=2");
                if (!next) {
                    exchange.getResponseHeaders().set("Link",
                            "<" + url() + "/installation/repositories?page=2>; rel=\"next\"");
                }
                var repositories = new ArrayList<Map<String, Object>>();
                repositories.add(Map.of("id", next ? 42 : 41, "full_name", next ? "sandbox/second" : "sandbox/first"));
                if (next) {
                    for (int i = 0; i < loadRepositories; i++) {
                        repositories.add(Map.of("id", 10_000 + i, "full_name", "sandbox/load-" + i));
                    }
                }
                reply(exchange, 200, Map.of("repositories", repositories));
                return;
            }
            if (path.matches("/user/[0-9]+")) {
                long id = Long.parseLong(path.substring(6));
                reply(exchange, id == 99 ? 404 : 200, Map.of("id", id, "login", "github-" + id));
                return;
            }
            if (path.equals("/orgs/sandbox/teams") && method.equals("POST")) {
                String slug = body.path("name").asString().toLowerCase(Locale.ROOT).replace(' ', '-');
                var team = Map.<String, Object>of("id", ids.incrementAndGet(), "slug", slug, "description",
                        body.path("description").asString());
                teams.put(slug, team);
                reply(exchange, 201, team);
                return;
            }
            if (path.matches("/orgs/sandbox/teams/[^/]+")) {
                var team = teams.get(path.substring(path.lastIndexOf('/') + 1));
                reply(exchange, team == null ? 404 : 200, team);
                return;
            }
            if (path.contains("/teams/") && path.contains("/repos/")) {
                String[] parts = path.split("/");
                String repo = parts[parts.length - 2] + "/" + parts[parts.length - 1];
                if (method.equals("PUT")) {
                    repoTeams.computeIfAbsent(repo, ignored -> new ConcurrentHashMap<>()).put(parts[4],
                            body.path("permission").asString());
                }
                if (method.equals("DELETE")) {
                    repoTeams.getOrDefault(repo, Map.of()).remove(parts[4]);
                }
                reply(exchange, 204, null);
                return;
            }
            if (path.contains("/teams/") && path.contains("/memberships/")) {
                String key = path.substring("/orgs/sandbox/teams/".length());
                String slug = key.substring(0, key.indexOf('/'));
                String login = key.substring(key.lastIndexOf('/') + 1);
                if (method.equals("PUT")) {
                    joinedTeams.add(key);
                }
                if (method.equals("DELETE")) {
                    joinedTeams.remove(key);
                    dropPendingTeam(login, slug);
                    reply(exchange, 204, null);
                    return;
                }
                boolean pending = invitedTeams(login).contains(teamId(slug));
                reply(exchange, joinedTeams.contains(key) || pending ? 200 : 404,
                        Map.of("state", joinedTeams.contains(key) ? "active" : "pending"));
                return;
            }
            if (path.equals("/orgs/sandbox/members")) {
                String query = exchange.getRequestURI().getQuery();
                var logins = new TreeSet<>(owners);
                if (query == null || !query.contains("role=admin")) {
                    logins.addAll(activeUsers);
                }
                reply(exchange, 200, logins.stream()
                        .map(login -> Map.of("id", Long.parseLong(login.substring("github-".length())), "login", login))
                        .toList());
                return;
            }
            if (path.startsWith("/orgs/sandbox/memberships/")) {
                String login = path.substring(path.lastIndexOf('/') + 1);
                boolean member = activeUsers.contains(login) || owners.contains(login);
                boolean invited = invitations.values().stream().anyMatch(invite -> login.equals(invitee(invite)));
                if (method.equals("DELETE")) {
                    activeUsers.remove(login);
                    invitations.values().removeIf(invite -> login.equals(invitee(invite)));
                    reply(exchange, member || invited ? 204 : 404, null);
                    return;
                }
                reply(exchange, member || invited ? 200 : 404, Map.of("state", member ? "active" : "pending", "role",
                        owners.contains(login) ? "admin" : "member"));
                return;
            }
            if (path.equals("/orgs/sandbox/invitations")) {
                if (method.equals("POST")) {
                    long id = ids.incrementAndGet();
                    invitations.put(id, body);
                    reply(exchange, 201, Map.of("id", id));
                }
                else {
                    reply(exchange, 200, invitations.entrySet().stream().map(item -> Map.of("id", item.getKey(),
                            "login", "github-" + item.getValue().path("invitee_id").asLong())).toList());
                }
                return;
            }
            if (path.matches("/orgs/sandbox/invitations/[^/]+/teams")) {
                long id = Long.parseLong(path.split("/")[4]);
                reply(exchange, 200, invitations.get(id).path("team_ids").valueStream()
                        .map(team -> Map.of("id", team.asLong())).toList());
                return;
            }
            if (path.startsWith("/orgs/sandbox/invitations/") && method.equals("DELETE")) {
                invitations.remove(Long.parseLong(path.substring(path.lastIndexOf('/') + 1)));
                reply(exchange, 204, null);
                return;
            }
            if (path.endsWith("/failed_invitations")) {
                reply(exchange, 200, failedInvitations.stream().map(id -> Map.of("id", id)).toList());
                return;
            }
            reply(exchange, 404, Map.of("message", "not found"));
        }
    }

    /** Creates a team that Lanyard does not know, as someone would on GitHub. */
    long unknownTeam(String slug, Long parent) {
        long id = ids.incrementAndGet();
        teams.put(slug, Map.of("id", id, "slug", slug, "description", "made on GitHub"));
        if (parent != null) {
            teamParents.put(slug, parent);
        }
        return id;
    }

    private boolean enforcement(HttpExchange exchange, String method, String path) throws IOException {
        if (path.equals("/orgs/sandbox/teams") && method.equals("GET")) {
            reply(exchange, 200, teams.values().stream().map(team -> {
                var view = new HashMap<String, Object>(team);
                Long parent = teamParents.get((String) team.get("slug"));
                view.put("name", team.get("slug"));
                if (parent != null) {
                    view.put("parent", Map.of("id", parent));
                }
                return view;
            }).toList());
            return true;
        }
        if (path.matches("/orgs/sandbox/teams/[^/]+") && method.equals("DELETE")) {
            String slug = path.substring(path.lastIndexOf('/') + 1);
            var removed = teams.remove(slug);
            if (removed != null) {
                long id = ((Number) removed.get("id")).longValue();
                // GitHub deletes child teams with their parent.
                teamParents.entrySet().stream().filter(entry -> entry.getValue() == id).map(Map.Entry::getKey).toList()
                        .forEach(child -> {
                            teams.remove(child);
                            teamParents.remove(child);
                        });
                repoTeams.values().forEach(roles -> roles.remove(slug));
            }
            reply(exchange, removed == null ? 404 : 204, null);
            return true;
        }
        if (path.matches("/orgs/sandbox/teams/[^/]+/members")) {
            String slug = path.split("/")[4];
            reply(exchange, 200, users(teamMembers(slug)));
            return true;
        }
        if (path.equals("/orgs/sandbox/outside_collaborators")) {
            reply(exchange, 200, users(outsideCollaborators));
            return true;
        }
        if (path.startsWith("/orgs/sandbox/outside_collaborators/") && method.equals("DELETE")) {
            String login = path.substring(path.lastIndexOf('/') + 1);
            boolean removed = outsideCollaborators.remove(login);
            collaborators.values().forEach(people -> people.remove(login));
            reply(exchange, removed ? 204 : 404, null);
            return true;
        }
        if (!path.startsWith("/repos/sandbox/")) {
            return false;
        }
        String[] parts = path.split("/");
        String repo = parts[2] + "/" + parts[3];
        String resource = parts.length > 4 ? parts[4] : "";
        if (resource.equals("teams")) {
            reply(exchange, 200,
                    repoTeams.getOrDefault(repo, Map.of()).entrySet().stream()
                            .filter(entry -> teams.containsKey(entry.getKey()))
                            .map(entry -> Map.of("id", teams.get(entry.getKey()).get("id"), "slug", entry.getKey(),
                                    "permission", entry.getValue()))
                            .toList());
            return true;
        }
        if (resource.equals("collaborators") && parts.length == 5) {
            String query = exchange.getRequestURI().getQuery();
            var people = new HashMap<String, String>(collaborators.getOrDefault(repo, Map.of()));
            if (query != null && query.contains("affiliation=all")) {
                repoTeams.getOrDefault(repo, Map.of())
                        .forEach((slug, role) -> teamMembers(slug).forEach(login -> people.putIfAbsent(login, role)));
                owners.forEach(login -> people.put(login, "admin"));
                if (basePermission != null) {
                    activeUsers.forEach(login -> people.putIfAbsent(login, basePermission));
                }
            }
            reply(exchange, 200, people.entrySet().stream().map(
                    entry -> Map.of("id", id(entry.getKey()), "login", entry.getKey(), "role_name", entry.getValue()))
                    .toList());
            return true;
        }
        if (resource.equals("collaborators") && method.equals("DELETE")) {
            var removed = collaborators.getOrDefault(repo, new HashMap<>()).remove(parts[5]);
            reply(exchange, removed == null ? 404 : 204, null);
            return true;
        }
        if (resource.equals("invitations") && parts.length == 5) {
            reply(exchange, 200, repoInvitations.getOrDefault(repo, Map.of()).entrySet().stream()
                    .map(entry -> Map.of("id", entry.getKey(), "invitee",
                            Map.of("id", id(entry.getValue()), "login", entry.getValue()), "permissions", "write"))
                    .toList());
            return true;
        }
        if (resource.equals("invitations") && method.equals("DELETE")) {
            var removed = repoInvitations.getOrDefault(repo, new HashMap<>()).remove(Long.parseLong(parts[5]));
            reply(exchange, removed == null ? 404 : 204, null);
            return true;
        }
        return false;
    }

    private Set<String> teamMembers(String slug) {
        var members = new TreeSet<String>();
        String prefix = slug + "/memberships/";
        joinedTeams.stream().filter(key -> key.startsWith(prefix))
                .forEach(key -> members.add(key.substring(prefix.length())));
        return members;
    }

    private static long id(String login) {
        return Long.parseLong(login.substring("github-".length()));
    }

    private static List<Map<String, Object>> users(Set<String> logins) {
        return logins.stream().sorted().map(login -> Map.<String, Object>of("id", id(login), "login", login)).toList();
    }

    private static String invitee(JsonNode invite) {
        return "github-" + invite.path("invitee_id").asLong();
    }

    private long teamId(String slug) {
        var team = teams.get(slug);
        return team == null ? -1 : ((Number) team.get("id")).longValue();
    }

    private Set<Long> invitedTeams(String login) {
        var ids = new HashSet<Long>();
        invitations.values().stream().filter(invite -> login.equals(invitee(invite)))
                .forEach(invite -> invite.path("team_ids").forEach(team -> ids.add(team.asLong())));
        return ids;
    }

    /** Like GitHub, deleting a pending team membership takes the team out of the person's open org invitation. */
    private void dropPendingTeam(String login, String slug) {
        long team = teamId(slug);
        invitations.replaceAll((id, invite) -> {
            if (!login.equals(invitee(invite))) {
                return invite;
            }
            var copy = (ObjectNode) invite.deepCopy();
            var remaining = copy.putArray("team_ids");
            invite.path("team_ids").forEach(item -> {
                if (item.asLong() != team) {
                    remaining.add(item.asLong());
                }
            });
            return copy;
        });
    }

    private void reply(HttpExchange exchange, int status, Object body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        if (status == 204) {
            exchange.sendResponseHeaders(status, -1);
        }
        else {
            byte[] bytes = json.writeValueAsBytes(body == null ? Map.of() : body);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
