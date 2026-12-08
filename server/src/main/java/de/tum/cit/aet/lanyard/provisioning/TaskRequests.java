package de.tum.cit.aet.lanyard.provisioning;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Payload;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Repo;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRequest;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;

import java.util.UUID;

/** Builds provisioning task requests with their deduplication keys and lanes. */
public final class TaskRequests {

    private TaskRequests() {
    }

    public static String addition(UUID membershipId) {
        return "add:" + membershipId;
    }

    public static String removal(UUID membershipId) {
        return "remove:" + membershipId;
    }

    public static String exit(Org org, User user) {
        return "exit:" + personLane(org, user);
    }

    private static String personLane(Org org, User user) {
        return "person:" + org.id() + ":" + user.id();
    }

    private static String teamLane(Org org, Team team) {
        return "team:" + org.id() + ":" + team.slug();
    }

    public static TaskRequest member(Type type, UUID project, UUID membership, Org org, Team team, User user,
            Long invitationId) {
        return new TaskRequest(type, type == Type.ADD_MEMBER ? addition(membership) : removal(membership),
                personLane(org, user), membership, project,
                new Payload(org, team, null, user, null, null, null, invitationId));
    }

    public static TaskRequest removeOrg(UUID project, Org org, User user) {
        return new TaskRequest(Type.REMOVE_FROM_ORG, exit(org, user), personLane(org, user), null, project,
                new Payload(org, null, null, user, null, null, null, null));
    }

    public static TaskRequest createTeam(UUID project, Org org, Team team, String name) {
        return new TaskRequest(Type.CREATE_TEAM, "create:" + teamLane(org, team), teamLane(org, team), null, project,
                new Payload(org, team, null, null, name, name + " (managed by Lanyard)", null, null));
    }

    /** Deletes a project team on GitHub when its project is deleted (PRJ-9, DD-35); runs in the team's lane. */
    public static TaskRequest deleteTeam(UUID project, Org org, Team team) {
        return new TaskRequest(Type.DELETE_TEAM, "delete:" + teamLane(org, team), teamLane(org, team), null, project,
                new Payload(org, team, null, null, null, null, null, null));
    }

    /** The deduplication key prefix of every enforcement task of the org (spec 010). */
    public static String enforcementPrefix(Org org) {
        return "enf:" + org.id() + ":";
    }

    /**
     * An enforcement task. The key {@code enf:{org}:{type}:{repo}:{subject}} keeps a later run from queueing the same
     * change twice while the first is pending. A team member change names both the team and the person, so each
     * drifted member of one team gets a task of its own (spec 010 FR-007).
     */
    public static TaskRequest enforcement(Type type, Org org, Team team, Repo repo, User user, Long invitationId,
            String permission) {
        String subject = team != null && user != null ? "team-" + team.id() + ":user-" + user.id()
                : team != null ? "team-" + team.id() : user != null ? "user-" + user.id() : "-";
        String key = enforcementPrefix(org) + type + ":" + (repo == null ? "-" : repo.id()) + ":" + subject
                + (invitationId == null ? "" : ":" + invitationId);
        String lane = team != null ? teamLane(org, team)
                : user != null ? personLane(org, user) : "repo:" + org.id() + ":" + (repo == null ? "-" : repo.id());
        return new TaskRequest(type, key, lane, null, null,
                new Payload(org, team, repo, user, null, null, permission, invitationId));
    }

    public static TaskRequest repoRole(Type type, UUID project, Org org, Team team, Repo repo, String permission) {
        String lane = teamLane(org, team);
        return new TaskRequest(type, type + ":" + lane + ":" + repo.id(), lane, null, project,
                new Payload(org, team, repo, null, null, null, permission, null));
    }
}
