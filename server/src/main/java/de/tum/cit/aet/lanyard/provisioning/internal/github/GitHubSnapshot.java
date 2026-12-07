package de.tum.cit.aet.lanyard.provisioning.internal.github;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Access;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Invitation;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.OrgSnapshot;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.SnapshotRepository;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.SnapshotTeam;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.ORG_READ;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

/**
 * Reads everything enforcement compares with read-only tokens (spec 010 FR-004, FR-018). A failed call throws, so the
 * caller never sees a partial picture.
 */
@Component
public class GitHubSnapshot {

    private final GitHubGateway github;

    GitHubSnapshot(GitHubGateway github) {
        this.github = github;
    }

    public OrgSnapshot read(Org org) {
        long installation = org.installationId();
        String login = org.login();
        var teams = list(installation, "/orgs/{org}/teams", login).stream().map(team -> new SnapshotTeam(
                team.required("id").asLong(), team.required("slug").asString(),
                team.path("name").asString(team.required("slug").asString()),
                team.path("parent").isObject() ? team.path("parent").required("id").asLong() : null,
                users(list(installation, "/orgs/{org}/teams/{team}/members", login, team.required("slug").asString()))))
                .toList();
        var repositories = github.list(installation, ORG_READ, "repositories", "/installation/repositories").stream()
                .map(repo -> repository(installation, repo.required("id").asLong(),
                        repo.required("full_name").asString()))
                .toList();
        var owners = users(
                github.list(installation, ORG_READ, null, Map.of("role", "admin"), "/orgs/{org}/members", login));
        var members = users(list(installation, "/orgs/{org}/members", login));
        var outside = users(list(installation, "/orgs/{org}/outside_collaborators", login));
        var invitations = list(installation, "/orgs/{org}/invitations", login).stream()
                .map(invite -> new Invitation(invite.required("id").asLong(), 0, invite.path("login").asString(null),
                        invite.path("role").asString("direct_member")))
                .toList();
        return new OrgSnapshot(teams, repositories, owners, members, outside, invitations);
    }

    private SnapshotRepository repository(long installation, long id, String fullName) {
        String[] name = fullName.split("/", 2);
        var teams = list(installation, "/repos/{owner}/{repo}/teams", name[0], name[1]).stream()
                .map(team -> new Access(team.required("id").asLong(), team.required("slug").asString(),
                        team.path("permission").asString("")))
                .toList();
        var direct = collaborators(installation, "direct", name);
        var all = collaborators(installation, "all", name);
        var invitations = list(installation, "/repos/{owner}/{repo}/invitations", name[0], name[1]).stream()
                .map(invite -> new Invitation(invite.required("id").asLong(),
                        invite.path("invitee").path("id").asLong(), invite.path("invitee").path("login").asString(null),
                        invite.path("permissions").asString("")))
                .toList();
        return new SnapshotRepository(id, fullName, teams, direct, all, invitations);
    }

    private List<Access> collaborators(long installation, String affiliation, String[] name) {
        return github
                .list(installation, ORG_READ, null, Map.of("affiliation", affiliation),
                        "/repos/{owner}/{repo}/collaborators", name[0], name[1])
                .stream().map(user -> new Access(user.required("id").asLong(), user.required("login").asString(),
                        user.path("role_name").asString("")))
                .toList();
    }

    private List<JsonNode> list(long installation, String path, Object... parameters) {
        return github.list(installation, ORG_READ, null, path, parameters);
    }

    private static List<User> users(List<JsonNode> rows) {
        return rows.stream().map(user -> new User(user.required("id").asLong(), user.required("login").asString()))
                .toList();
    }
}
