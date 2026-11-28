package de.tum.cit.aet.lanyard.provisioning.internal.github;

import de.tum.cit.aet.lanyard.provisioning.internal.ResourceConnector;
import java.time.Clock;
import java.util.*;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.*;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.*;
import static org.springframework.http.HttpMethod.*;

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

    public Result execute(TaskRequest request, Payload payload) {
        return switch (request.type()) {
            case ADD_MEMBER -> addMember(request, payload);
            case REMOVE_MEMBER -> removeMember(payload);
            case REMOVE_FROM_ORG -> removeFromOrg(payload);
            case CREATE_TEAM -> createTeam(request, payload);
            case SET_TEAM_REPO_ROLE, REMOVE_TEAM_REPO -> repoRole(payload, request.type() == Type.SET_TEAM_REPO_ROLE);
        };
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
            JsonNode added = members(org, PUT, Map.of("role", "member"), TEAM_MEMBERSHIP,
                    org.login(), payload.team().slug(), user);
            if ("active".equals(added.path("state").asString())) {
                return Result.of(Outcome.ADDED);
            }
            return new Result(Outcome.INVITED, null, null, null);
        }
        var pending = invitations(org).stream().filter(invite -> invite.path("login").asString("").equalsIgnoreCase(user))
                .findFirst();
        if (pending.isPresent()) {
            long id = pending.get().required("id").asLong();
            var teams = github.list(org.installationId(), MEMBERS_READ, null, INVITATIONS + "/{id}/teams", org.login(), id);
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
        } catch (GitHubFailure error) {
            if (error.status() == 422) {
                throw GitHubFailure.waiting(clock.instant().plusSeconds(900), "GitHub invitation quota or pending invitation");
            }
            throw error;
        }
    }

    public Optional<Result> watch(Task task, Payload payload) {
        Org org = payload.org();
        String user = currentLogin(org, payload.user());
        var membership = optional(org, TEAM_MEMBERSHIP, org.login(), payload.team().slug(), user);
        if ("active".equals(membership.path("state").asString())) {
            return Optional.of(Result.of(Outcome.JOINED));
        }
        Long inviteId = task.result().invitationId();
        if (inviteId == null && "active".equals(optional(org, ORG_MEMBERSHIP, org.login(), user).path("state").asString())) {
            JsonNode added = members(org, PUT, Map.of("role", "member"), TEAM_MEMBERSHIP,
                    org.login(), payload.team().slug(), user);
            return "active".equals(added.path("state").asString())
                    ? Optional.of(Result.of(Outcome.JOINED)) : Optional.empty();
        }
        boolean failed = github.list(org.installationId(), MEMBERS_READ, null, "/orgs/{org}/failed_invitations", org.login())
                .stream().anyMatch(invite -> inviteId == null
                        ? user.equalsIgnoreCase(invite.path("login").asString("")) && !clock.instant().isBefore(task.outcomeAt().plusSeconds(7 * 86400L))
                        : invite.path("id").asLong() == inviteId);
        if (failed || !clock.instant().isBefore(task.outcomeAt().plusSeconds(7 * 86400L))
                && invitations(org).stream().noneMatch(invite -> user.equalsIgnoreCase(invite.path("login").asString("")))) {
            return Optional.of(Result.of(Outcome.INVITATION_FAILED));
        }
        return Optional.empty();
    }

    @Override
    public Result removeMember(Payload payload) {
        Org org = payload.org();
        if (payload.invitationId() != null) {
            delete(org, INVITATIONS + "/{id}", org.login(), payload.invitationId());
        }
        String user;
        try {
            user = currentLogin(org, payload.user());
        } catch (GitHubFailure error) {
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
        } catch (GitHubFailure error) {
            if (error.kind() == Failure.USER_GONE) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
        JsonNode membership = optional(org, ORG_MEMBERSHIP, org.login(), user);
        if ("admin".equals(membership.path("role").asString()) || "owner".equals(membership.path("role").asString())) {
            return Result.of(Outcome.SKIPPED_OWNER);
        }
        if (membership.isMissingNode() || membership.isNull()) {
            return Result.of(Outcome.ALREADY_DONE);
        }
        return delete(org, "/orgs/{org}/members/{user}", org.login(), user);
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
        if (payload.parentTeamId() != null) {
            fields.put("parent_team_id", payload.parentTeamId());
        }
        return created(github.call(org.installationId(), TEAM_SETUP, null, POST, fields,
                "/orgs/{org}/teams", org.login()));
    }

    private static Result created(JsonNode team) {
        return new Result(Outcome.TEAM_CREATED, team.required("id").asLong(), team.required("slug").asString(), null);
    }

    private Result repoRole(Payload payload, boolean add) {
        Org org = payload.org();
        String[] repo = payload.repo().fullName().split("/", 2);
        try {
            github.call(org.installationId(), REPO_WRITE, payload.repo().id(), add ? PUT : DELETE,
                    add ? Map.of("permission", payload.permission()) : null,
                    TEAM + "/repos/{owner}/{repo}", org.login(), payload.team().slug(), org.login(), repo[1]);
            return Result.of(add ? Outcome.ROLE_SET : Outcome.REMOVED);
        } catch (GitHubFailure error) {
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
        } catch (GitHubFailure error) {
            if (error.status() == 404) {
                return tools.jackson.databind.node.NullNode.getInstance();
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
        } catch (GitHubFailure error) {
            if (error.status() == 404) {
                return Result.of(Outcome.ALREADY_DONE);
            }
            throw error;
        }
    }
}
