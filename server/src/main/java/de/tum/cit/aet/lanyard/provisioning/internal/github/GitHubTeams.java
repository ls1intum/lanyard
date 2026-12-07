package de.tum.cit.aet.lanyard.provisioning.internal.github;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Payload;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Result;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRequest;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.MEMBERS_READ;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.MEMBERS_WRITE;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.REPO_WRITE;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.TEAM_SETUP;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.NullNode;

import de.tum.cit.aet.lanyard.provisioning.internal.ResourceConnector;

@Component
public class GitHubTeams implements ResourceConnector {

    private final GitHubGateway github;

    private final Clock clock;

    GitHubTeams(GitHubGateway github, Clock clock) {
        this.github = github;
        this.clock = clock;
    }

    private static final String TEAM = "/orgs/{org}/teams/{team}";

    private static final String ORG_MEMBERSHIP = "/orgs/{org}/memberships/{user}";

    private static final String TEAM_MEMBERSHIP = TEAM + "/memberships/{user}";

    private static final String INVITATIONS = "/orgs/{org}/invitations";

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    public Result execute(TaskRequest request, Payload payload) {
        return switch (request.type()) {
            case ADD_MEMBER -> addMember(request, payload);
            case REMOVE_MEMBER -> removeMember(payload);
            case REMOVE_FROM_ORG -> removeFromOrg(payload);
            case CREATE_TEAM -> createTeam(request, payload);
            case SET_TEAM_REPO_ROLE, REMOVE_TEAM_REPO -> repoRole(payload, request.type() == Type.SET_TEAM_REPO_ROLE);
            case DELETE_TEAM -> deleteTeam(payload);
            case REMOVE_COLLABORATOR -> unlessOwner(payload, () -> {
                String[] repo = payload.repo().fullName().split("/", 2);
                return repoDelete(payload, "/repos/{owner}/{repo}/collaborators/{user}", repo[0], repo[1],
                        currentLogin(payload.org(), payload.user()));
            });
            case REMOVE_OUTSIDE_COLLABORATOR ->
                unlessOwner(payload, () -> delete(payload.org(), "/orgs/{org}/outside_collaborators/{user}",
                        payload.org().login(), currentLogin(payload.org(), payload.user())));
            case CANCEL_REPO_INVITATION -> {
                String[] repo = payload.repo().fullName().split("/", 2);
                yield repoDelete(payload, "/repos/{owner}/{repo}/invitations/{id}", repo[0], repo[1],
                        payload.invitationId());
            }
            case CANCEL_ORG_INVITATION ->
                delete(payload.org(), INVITATIONS + "/{id}", payload.org().login(), payload.invitationId());
        };
    }

    /**
     * Deletes an unknown team (spec 010 US3); GitHub deletes its child teams with it. A team that is gone, or whose
     * slug now names another team, counts as done.
     */
    private Result deleteTeam(Payload payload) {
        Org org = payload.org();
        JsonNode team = optional(org, TEAM, org.login(), payload.team().slug());
        if (team.path("id").asLong() != payload.team().id()) {
            return Result.of(Outcome.ALREADY_DONE);
        }
        return delete(org, TEAM, org.login(), payload.team().slug());
    }

    /** Owners are never changed (GA-12): every removal of a person reads their org role first. */
    private Result unlessOwner(Payload payload, Supplier<Result> removal) {
        Org org = payload.org();
        String user;
        try {
            user = currentLogin(org, payload.user());
        }
        catch (GitHubFailure error) {
            if (error.kind() == Failure.USER_GONE) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
        if ("admin".equals(optional(org, ORG_MEMBERSHIP, org.login(), user).path("role").asString())) {
            return Result.of(Outcome.SKIPPED_OWNER);
        }
        return removal.get();
    }

    private Result repoDelete(Payload payload, String path, Object... parameters) {
        try {
            github.call(payload.org().installationId(), REPO_WRITE, payload.repo().id(), DELETE, null, path,
                    parameters);
            return Result.of(Outcome.REMOVED);
        }
        catch (GitHubFailure error) {
            if (error.status() == 404) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
    }

    @Override
    public Result addMember(TaskRequest request, Payload payload) {
        Org org = payload.org();
        String user = currentLogin(org, payload.user());
        requireTeam(payload);
        JsonNode membership = optional(org, TEAM_MEMBERSHIP, org.login(), payload.team().slug(), user);
        if ("active".equals(membership.path("state").asString())) {
            return Result.of(Outcome.ADDED);
        }
        if ("active".equals(optional(org, ORG_MEMBERSHIP, org.login(), user).path("state").asString())) {
            JsonNode added = members(org, PUT, Map.of("role", "member"), TEAM_MEMBERSHIP, org.login(),
                    payload.team().slug(), user);
            if ("active".equals(added.path("state").asString())) {
                return Result.of(Outcome.ADDED);
            }
            return new Result(Outcome.INVITED, null, null, null);
        }
        var pending = invitations(org).stream()
                .filter(invite -> invite.path("login").asString("").equalsIgnoreCase(user)).findFirst();
        if (pending.isPresent()) {
            long id = pending.get().required("id").asLong();
            var teams = github.list(org.installationId(), MEMBERS_READ, null, INVITATIONS + "/{id}/teams", org.login(),
                    id);
            boolean contains = teams.stream().anyMatch(team -> team.path("id").asLong() == payload.team().id());
            if (contains) {
                return new Result(Outcome.INVITED, null, null, id);
            }
            return new Result(Outcome.INVITED, null, null, null);
        }
        try {
            JsonNode invited = members(org, POST, Map.of("invitee_id", payload.user().id(), "role", "direct_member",
                    "team_ids", List.of(payload.team().id())), INVITATIONS, org.login());
            return new Result(Outcome.INVITED, null, null, invited.required("id").asLong());
        }
        catch (GitHubFailure error) {
            if (error.status() == 422) {
                throw invitationRefused(error);
            }
            throw error;
        }
    }

    /**
     * Classifies a {@code 422} on {@code POST /orgs/{org}/invitations} by GitHub's error text (spec 003 FR-011):
     * the daily invitation quota waits until the next Europe/Berlin day without using an attempt; a person who
     * already is in the org or already has an invitation (a race with the reads above) is retried with backoff, and
     * the next attempt finds that state; an invitee GitHub refuses fails at once with {@code USER_GONE}; anything
     * else fails at once as {@code PERMANENT}.
     */
    private GitHubFailure invitationRefused(GitHubFailure error) {
        String detail = error.detail().toLowerCase(Locale.ROOT);
        if (detail.contains("rate limit")) {
            Instant nextDay = LocalDate.now(clock.withZone(BERLIN)).plusDays(1).atStartOfDay(BERLIN).toInstant();
            return GitHubFailure.waiting(nextDay, "GitHub invitation quota");
        }
        if (detail.contains("already")) {
            return new GitHubFailure(422, null, null, "GitHub answered HTTP 422: person already invited or in the org");
        }
        if (detail.contains("invitee") || detail.contains("user")) {
            return new GitHubFailure(422, null, Failure.USER_GONE, "GitHub refused to invite this user (HTTP 422)");
        }
        return new GitHubFailure(422, null, Failure.PERMANENT, "GitHub refused the invitation (HTTP 422)");
    }

    public Optional<Result> watch(Task task, Payload payload) {
        Org org = payload.org();
        String user = currentLogin(org, payload.user());
        var membership = optional(org, TEAM_MEMBERSHIP, org.login(), payload.team().slug(), user);
        if ("active".equals(membership.path("state").asString())) {
            return Optional.of(Result.of(Outcome.JOINED));
        }
        Long inviteId = task.result().invitationId();
        if (inviteId == null
                && "active".equals(optional(org, ORG_MEMBERSHIP, org.login(), user).path("state").asString())) {
            JsonNode added = members(org, PUT, Map.of("role", "member"), TEAM_MEMBERSHIP, org.login(),
                    payload.team().slug(), user);
            return "active".equals(added.path("state").asString()) ? Optional.of(Result.of(Outcome.JOINED))
                    : Optional.empty();
        }
        boolean failed = github
                .list(org.installationId(), MEMBERS_READ, null, "/orgs/{org}/failed_invitations", org.login()).stream()
                .anyMatch(invite -> inviteId == null
                        ? user.equalsIgnoreCase(invite.path("login").asString(""))
                                && !clock.instant().isBefore(task.outcomeAt().plusSeconds(7 * 86400L))
                        : invite.path("id").asLong() == inviteId);
        if (failed || !clock.instant().isBefore(task.outcomeAt().plusSeconds(7 * 86400L)) && invitations(org).stream()
                .noneMatch(invite -> user.equalsIgnoreCase(invite.path("login").asString("")))) {
            return Optional.of(Result.of(Outcome.INVITATION_FAILED));
        }
        return Optional.empty();
    }

    /**
     * Cancels the invitation only when the task carries its ID; Access Management leaves it out while another
     * membership of the person in the org relies on the same invitation (spec 003 FR-012). Deleting the team
     * membership also removes a pending one, so the team drops out of a kept invitation.
     */
    @Override
    public Result removeMember(Payload payload) {
        Org org = payload.org();
        if (payload.invitationId() != null) {
            delete(org, INVITATIONS + "/{id}", org.login(), payload.invitationId());
        }
        String user;
        try {
            user = currentLogin(org, payload.user());
        }
        catch (GitHubFailure error) {
            if (error.kind() == Failure.USER_GONE) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
        return delete(org, TEAM_MEMBERSHIP, org.login(), payload.team().slug(), user);
    }

    private Result removeFromOrg(Payload payload) {
        Org org = payload.org();
        String user;
        try {
            user = currentLogin(org, payload.user());
        }
        catch (GitHubFailure error) {
            if (error.kind() == Failure.USER_GONE) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
        JsonNode membership = optional(org, ORG_MEMBERSHIP, org.login(), user);
        if ("admin".equals(membership.path("role").asString())) {
            return Result.of(Outcome.SKIPPED_OWNER);
        }
        if (membership.isMissingNode() || membership.isNull()) {
            return Result.of(Outcome.ALREADY_DONE);
        }
        // Removes an active member and cancels a pending invitation alike (spec 003 FR-013).
        return delete(org, ORG_MEMBERSHIP, org.login(), user);
    }

    private Result createTeam(TaskRequest request, Payload payload) {
        Org org = payload.org();
        String marker = payload.description() + " [" + request.projectId() + "]";
        JsonNode existing = optional(org, TEAM, org.login(), payload.team().slug());
        if (!existing.isNull() && !existing.isMissingNode()) {
            if (!marker.equals(existing.path("description").asString())) {
                throw GitHubFailure.missing(Failure.PERMANENT, "A different GitHub team already uses this name");
            }
            return created(existing);
        }
        var fields = new HashMap<String, Object>();
        fields.put("name", payload.name());
        fields.put("description", marker);
        fields.put("privacy", "closed");
        return created(
                github.call(org.installationId(), TEAM_SETUP, null, POST, fields, "/orgs/{org}/teams", org.login()));
    }

    private static Result created(JsonNode team) {
        return new Result(Outcome.TEAM_CREATED, team.required("id").asLong(), team.required("slug").asString(), null);
    }

    private Result repoRole(Payload payload, boolean add) {
        Org org = payload.org();
        String[] repo = payload.repo().fullName().split("/", 2);
        try {
            github.call(org.installationId(), REPO_WRITE, payload.repo().id(), add ? PUT : DELETE,
                    add ? Map.of("permission", payload.permission()) : null, TEAM + "/repos/{owner}/{repo}",
                    org.login(), payload.team().slug(), org.login(), repo[1]);
            return Result.of(add ? Outcome.ROLE_SET : Outcome.REMOVED);
        }
        catch (GitHubFailure error) {
            if (!add && error.status() == 404) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            if (error.status() == 404) {
                requireTeam(payload);
            }
            throw error;
        }
    }

    @Override
    public List<String> listMembers(Org org, Team team) {
        return github.list(org.installationId(), MEMBERS_READ, null, TEAM + "/members", org.login(), team.slug())
                .stream().map(user -> user.required("login").asString()).toList();
    }

    private List<JsonNode> invitations(Org org) {
        return github.list(org.installationId(), MEMBERS_READ, null, INVITATIONS, org.login());
    }

    private void requireTeam(Payload payload) {
        Org org = payload.org();
        JsonNode team = optional(org, TEAM, org.login(), payload.team().slug());
        if (team.path("id").asLong() != payload.team().id()) {
            throw GitHubFailure.missing(Failure.TEAM_MISSING, "GitHub team is missing");
        }
    }

    private String currentLogin(Org org, User user) {
        JsonNode profile = optional(org, "/user/{id}", user.id());
        if (profile.path("id").asLong() != user.id()) {
            throw GitHubFailure.missing(Failure.USER_GONE, "GitHub user is missing");
        }
        return profile.required("login").asString();
    }

    private JsonNode optional(Org org, String path, Object... parameters) {
        try {
            return github.call(org.installationId(), MEMBERS_READ, null, GET, null, path, parameters);
        }
        catch (GitHubFailure error) {
            if (error.status() == 404) {
                return NullNode.getInstance();
            }
            throw error;
        }
    }

    private JsonNode members(Org org, HttpMethod method, Object body, String path, Object... parameters) {
        return github.call(org.installationId(), MEMBERS_WRITE, null, method, body, path, parameters);
    }

    private Result delete(Org org, String path, Object... parameters) {
        try {
            members(org, DELETE, null, path, parameters);
            return Result.of(Outcome.REMOVED);
        }
        catch (GitHubFailure error) {
            if (error.status() == 404) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
    }
}
