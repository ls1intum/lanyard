package de.tum.cit.aet.lanyard.provisioning.internal.github;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.platform.PublicAddress;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;

@Component
public class GitHubGateway {

    public enum Scope {
        MEMBERS_READ, MEMBERS_WRITE, TEAM_SETUP, REPO_WRITE, REPOS_READ, ORG_READ
    }

    record TokenKey(long installation, Scope scope, Long repository) {
    }

    record Token(String value, Instant expires) {
    }

    record Reply(JsonNode body, HttpHeaders headers) {
    }

    private static final class Limit {

        final Semaphore calls = new Semaphore(4);

        final ReentrantLock writes = new ReentrantLock();

        volatile Instant pausedUntil = Instant.MIN;

        Instant nextWrite = Instant.MIN;
    }

    private final URI base;

    private final RestClient http;

    private final JsonMapper json;

    private final AppToken app;

    private final Clock clock;

    private final Duration writePause;

    private final int reserve;

    private final Map<TokenKey, Token> tokens = new ConcurrentHashMap<>();

    private final Map<Long, Limit> limits = new ConcurrentHashMap<>();

    private final Limit appLimit = new Limit();

    GitHubGateway(@Value("${lanyard.github.api-url:https://api.github.com}") URI address,
            @Value("${lanyard.github.write-pause:PT1S}") Duration pause,
            @Value("${lanyard.github.rate-reserve:50}") int reserve, JsonMapper json, AppToken app, Clock clock,
            PublicAddress publicAddress) {
        base = publicAddress.require("lanyard.github.api-url", address);
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        http = RestClient.builder().requestFactory(factory).defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28").build();
        this.json = json;
        this.app = app;
        this.clock = clock;
        writePause = pause;
        this.reserve = reserve;
    }

    public JsonNode publicGet(String path, Object... params) {
        return exchange(HttpMethod.GET, uri(path, params), null, null, null).body();
    }

    public JsonNode appGet(String path, Object... params) {
        if (!appLimit.calls.tryAcquire()) {
            throw GitHubFailure.waiting(clock.instant().plusSeconds(1), "GitHub App connection limit");
        }
        try {
            if (clock.instant().isBefore(appLimit.pausedUntil)) {
                throw GitHubFailure.waiting(appLimit.pausedUntil, "GitHub App rate limit");
            }
            return exchange(HttpMethod.GET, uri(path, params), app.signed(), null, appLimit).body();
        }
        finally {
            appLimit.calls.release();
        }
    }

    public JsonNode call(long id, Scope scope, Long repo, HttpMethod method, Object body, String path,
            Object... params) {
        return installed(new TokenKey(id, scope, repo), method, uri(path, params), body).body();
    }

    public List<JsonNode> list(long id, Scope scope, String arrayKey, String path, Object... params) {
        return list(id, scope, arrayKey, Map.of(), path, params);
    }

    /** Reads all pages of a list; {@code query} adds plain query parameters such as {@code role=admin}. */
    public List<JsonNode> list(long id, Scope scope, String arrayKey, Map<String, String> query, String path,
            Object... params) {
        var first = UriComponentsBuilder.fromUri(uri(path, params));
        query.forEach(first::queryParam);
        URI next = first.queryParam("per_page", 100).build(true).toUri();
        Set<URI> visited = new HashSet<>();
        var rows = new ArrayList<JsonNode>();
        var key = new TokenKey(id, scope, null);
        while (next != null && visited.add(next) && sameOrigin(next)) {
            Reply reply = installed(key, HttpMethod.GET, next, null);
            JsonNode page = arrayKey == null ? reply.body() : reply.body().path(arrayKey);
            if (!page.isArray()) {
                throw new GitHubFailure(0, null, null, "GitHub returned an invalid list");
            }
            page.forEach(rows::add);
            next = nextLink(reply.headers());
        }
        if (next != null) {
            throw new GitHubFailure(0, null, null, "GitHub returned an invalid pagination link");
        }
        return rows;
    }

    public void invalidate(long installation) {
        tokens.keySet().removeIf(key -> key.installation() == installation);
    }

    private Reply installed(TokenKey key, HttpMethod method, URI uri, Object body) {
        Limit limit = limits.computeIfAbsent(key.installation(), ignored -> new Limit());
        boolean write = !method.equals(HttpMethod.GET);
        if (!limit.calls.tryAcquire()) {
            throw GitHubFailure.waiting(clock.instant().plusSeconds(1), "GitHub connection limit");
        }
        boolean acquiredWrite = false;
        try {
            if (clock.instant().isBefore(limit.pausedUntil)) {
                throw GitHubFailure.waiting(limit.pausedUntil, "GitHub rate limit");
            }
            if (write) {
                acquiredWrite = limit.writes.tryLock();
                if (!acquiredWrite || !writePause.isZero() && clock.instant().isBefore(limit.nextWrite)) {
                    throw GitHubFailure.waiting(clock.instant().plus(writePause).plusMillis(1), "GitHub write pacing");
                }
            }
            Token token = tokens.compute(key,
                    (ignored, cached) -> cached != null && clock.instant().plusSeconds(60).isBefore(cached.expires())
                            ? cached
                            : mint(key, limit));
            if (write) {
                try {
                    return exchange(method, uri, token.value(), body, limit);
                }
                finally {
                    limit.nextWrite = clock.instant().plus(writePause);
                }
            }
            return exchange(method, uri, token.value(), body, limit);
        }
        catch (GitHubFailure error) {
            if (error.status() == 401) {
                tokens.remove(key);
            }
            throw error;
        }
        finally {
            if (acquiredWrite) {
                limit.writes.unlock();
            }
            limit.calls.release();
        }
    }

    private Token mint(TokenKey key, Limit limit) {
        var permissions = switch (key.scope()) {
            case MEMBERS_READ -> Map.of("members", "read");
            case MEMBERS_WRITE -> Map.of("members", "write");
            case TEAM_SETUP, REPO_WRITE -> Map.of("members", "write", "administration", "write");
            case REPOS_READ -> Map.of("metadata", "read");
            case ORG_READ -> Map.of("members", "read", "administration", "read", "metadata", "read");
        };
        var body = new HashMap<String, Object>();
        body.put("permissions", permissions);
        if (key.repository() != null) {
            body.put("repository_ids", List.of(key.repository()));
        }
        JsonNode reply = exchange(HttpMethod.POST, uri("/app/installations/{id}/access_tokens", key.installation()),
                app.signed(), body, limit).body();
        return new Token(reply.required("token").asString(), Instant.parse(reply.required("expires_at").asString()));
    }

    private Reply exchange(HttpMethod method, URI uri, String token, Object body, Limit limit) {
        try {
            var request = http.method(method).uri(uri);
            if (token != null) {
                request.headers(headers -> headers.setBearerAuth(token));
            }
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            return request.exchange((ignored, response) -> {
                int status = response.getStatusCode().value();
                HttpHeaders headers = response.getHeaders();
                String detail = response.getStatusCode().is2xxSuccessful() ? "" : detail(response.getBody());
                boolean limited = rateLimited(status, headers, detail);
                if (limit != null && (limited || number(headers, "x-ratelimit-remaining", Long.MAX_VALUE) < reserve)) {
                    long retry = number(headers, "retry-after", -1);
                    long reset = number(headers, "x-ratelimit-reset", -1);
                    Instant now = clock.instant();
                    Instant resume = retry >= 0 ? now.plusSeconds(retry)
                            : reset >= 0 ? Instant.ofEpochSecond(reset) : now.plusSeconds(60);
                    limit.pausedUntil = resume.isAfter(now) ? resume : now.plusSeconds(60);
                    if (limited) {
                        throw new GitHubFailure(status, limit.pausedUntil, null, "GitHub rate limit (" + status + ")");
                    }
                }
                if (!response.getStatusCode().is2xxSuccessful()) {
                    Failure kind = status >= 400 && status < 500 && status != 404 && status != 422 ? Failure.PERMANENT
                            : null;
                    throw new GitHubFailure(status, null, kind, "GitHub answered HTTP " + status, detail);
                }
                var input = response.getBody();
                if (status == 204 || input == null) {
                    return new Reply(json.nullNode(), headers);
                }
                JsonNode parsed = json.readTree(input);
                return new Reply(parsed == null ? json.nullNode() : parsed, headers);
            });
        }
        catch (RestClientException | JacksonException error) {
            throw new GitHubFailure(0, null, null, "GitHub could not be reached or returned an invalid response");
        }
    }

    private URI uri(String path, Object... params) {
        return UriComponentsBuilder.fromUri(base).path(path).encode().buildAndExpand(params).toUri();
    }

    private boolean sameOrigin(URI uri) {
        return base.getScheme().equals(uri.getScheme()) && base.getAuthority().equals(uri.getAuthority())
                && uri.getUserInfo() == null;
    }

    /**
     * GitHub sends the {@code x-ratelimit-*} headers on every response, so a {@code 403} is a rate limit only when
     * GitHub says so: with {@code retry-after}, with {@code x-ratelimit-remaining: 0}, or with a message about a
     * (secondary) rate limit. Any other {@code 403} is a missing permission and fails like other errors (spec 003
     * FR-022).
     */
    static boolean rateLimited(int status, HttpHeaders headers, String detail) {
        if (status == 429) {
            return true;
        }
        return status == 403
                && (headers.getFirst("retry-after") != null || number(headers, "x-ratelimit-remaining", -1) == 0
                        || detail.toLowerCase(Locale.ROOT).contains("rate limit"));
    }

    private String detail(InputStream input) {
        if (input == null) {
            return "";
        }
        try {
            JsonNode body = json.readTree(input.readNBytes(64 * 1024));
            if (body == null || !body.isObject()) {
                return "";
            }
            var parts = new ArrayList<String>();
            parts.add(body.path("message").asString(""));
            body.path("errors").forEach(error -> {
                if (error.isObject()) {
                    parts.add(error.path("field").asString(""));
                    parts.add(error.path("code").asString(""));
                    parts.add(error.path("message").asString(""));
                }
                else {
                    parts.add(error.asString(""));
                }
            });
            return String.join(" ", parts.stream().filter(part -> !part.isBlank()).toList());
        }
        catch (IOException | JacksonException error) {
            return "";
        }
    }

    private static long number(HttpHeaders headers, String name, long fallback) {
        try {
            return Long.parseLong(headers.getFirst(name));
        }
        catch (NumberFormatException error) {
            return fallback;
        }
    }

    private static URI nextLink(HttpHeaders headers) {
        for (String header : headers.getOrEmpty(HttpHeaders.LINK)) {
            for (String link : header.split(",")) {
                int end = link.indexOf('>');
                if (link.stripLeading().startsWith("<") && end > 0 && link.substring(end).contains("rel=\"next\"")) {
                    return URI.create(link.substring(link.indexOf('<') + 1, end));
                }
            }
        }
        return null;
    }
}
