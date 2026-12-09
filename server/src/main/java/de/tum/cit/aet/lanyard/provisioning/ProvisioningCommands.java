package de.tum.cit.aet.lanyard.provisioning;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Queues GitHub changes in the provisioning outbox and reports their outcome. */
public interface ProvisioningCommands {

    enum Type {
        ADD_MEMBER, REMOVE_MEMBER, REMOVE_FROM_ORG, CREATE_TEAM, SET_TEAM_REPO_ROLE, REMOVE_TEAM_REPO,
        // Enforcement (spec 010):
        DELETE_TEAM, REMOVE_COLLABORATOR, REMOVE_OUTSIDE_COLLABORATOR, CANCEL_REPO_INVITATION, CANCEL_ORG_INVITATION
    }

    enum Status {
        PENDING, DONE, FAILED
    }

    enum Outcome {
        ADDED, INVITED, JOINED, INVITATION_FAILED, REMOVED, ALREADY_DONE, TEAM_CREATED, ROLE_SET, CANCELLED,
        SKIPPED_OWNER
    }

    enum Failure {
        USER_GONE, TEAM_MISSING, PERMANENT, RETRIES_EXHAUSTED
    }

    record Org(long id, String login, long installationId) {
    }

    record Team(Long id, String slug, String role) {
    }

    record Repo(long id, String fullName) {
    }

    record User(long id, String login) {
    }

    record Payload(Org org, Team team, Repo repo, User user, String name, String description, String permission,
            Long invitationId) {
    }

    record TaskRequest(Type type, String dedupeKey, String lane, UUID membershipId, UUID projectId, Payload payload) {
    }

    record Result(Outcome outcome, Long githubTeamId, String slug, Long invitationId) {

        public static Result of(Outcome outcome) {
            return new Result(outcome, null, null, null);
        }
    }

    record Task(UUID id, TaskRequest request, Status status, int attempts, Result result, Failure failure,
            String lastError, Instant outcomeAt, Instant appliedAt) {
    }

    /** Which tasks the GitHub change log lists: failed, retrying (pending after an error), queued or done. */
    enum RunFilter {
        ATTENTION, FAILED, RETRYING, QUEUED, DONE, ALL
    }

    /** A task with the scheduling details the GitHub change log shows to platform admins. */
    record TaskRun(Task task, long position, Instant nextAttemptAt, Instant lastRequeuedAt, Instant lastReportedAt) {
    }

    /**
     * A page of task runs, newest first, with the number of failed, retrying and queued tasks overall and the attempts
     * the worker makes before a task fails.
     */
    record TaskRunPage(List<TaskRun> items, long total, long failed, long retrying, long queued, int maxAttempts) {
    }

    record GitHubOrg(long id, String login) {
    }

    record Installation(long id, long accountId, String accountType, String repositorySelection, boolean suspended,
            Map<String, String> permissions) {
    }

    /** A team of the org with its parent and members (child team members included, as GitHub lists them). */
    record SnapshotTeam(long id, String slug, String name, Long parentId, List<User> members) {
    }

    /** Access to a repository: a team (ID and slug) or a person (ID and login), with GitHub's role name. */
    record Access(long id, String name, String permission) {
    }

    /** An invitation; {@code userId} is 0 when GitHub does not name the invitee. */
    record Invitation(long id, long userId, String login, String role) {
    }

    record SnapshotRepository(long id, String fullName, List<Access> teams, List<Access> directCollaborators,
            List<Access> allCollaborators, List<Invitation> invitations) {
    }

    /** Everything enforcement compares, read completely before anything is decided (spec 010 FR-004). */
    record OrgSnapshot(List<SnapshotTeam> teams, List<SnapshotRepository> repositories, List<User> owners,
            List<User> members, List<User> outsideCollaborators, List<Invitation> invitations) {
    }

    /** People and teams of the org that pending or failed tasks will still change (spec 010 FR-010). */
    record PendingWork(Set<Long> users, Set<String> teamSlugs) {
    }

    UUID queue(TaskRequest request);

    /** Cancels the open tasks whose deduplication key starts with the prefix; returns how many. */
    int cancelPendingWithPrefix(String prefix);

    /** Reads the whole org with read-only tokens; fails with {@code 503 github_unavailable} on any failed read. */
    OrgSnapshot snapshot(Org org);

    PendingWork pendingWork(long orgId);

    boolean cancelPending(String key);

    /**
     * Cancels every pending or failed task of the GitHub org and stops watching its invitations, when the org is
     * removed
     * from Lanyard (spec 017); returns how many tasks were cancelled.
     */
    int cancelOpenTasks(long githubOrgId);

    List<Task> tasksOf(UUID membershipId);

    /** Whether a task of these memberships is still pending or failed (spec 019). */
    boolean hasOpenTasks(Collection<UUID> membershipIds);

    /** Deletes the tasks of these memberships when their account is deleted (spec 019 FR-003); returns how many. */
    int deleteTasks(Collection<UUID> membershipIds);

    /** The newest {@code ADD_MEMBER} task of each membership, in one read (spec 009). */
    Map<UUID, Task> latestAdditions(Collection<UUID> membershipIds);

    List<Task> unappliedOutcomes(int limit);

    Optional<Task> outcome(UUID taskId);

    Optional<Task> lockUnapplied(UUID taskId);

    void markApplied(UUID taskId);

    GitHubOrg resolveOrg(String login);

    Optional<Installation> findOrgInstallation(String orgLogin);

    List<Repo> listRepositories(long installationId);

    Optional<Team> findTeam(long installationId, String orgLogin, String slug);

    /** The owners of the org ({@code GET /orgs/{org}/members?role=admin}, all pages); never changes them. */
    List<User> listOwners(long installationId, String orgLogin);

    void registerInstallation(long installationId, long orgId, String login);

    void pauseInstallation(long installationId, long orgId);

    int requeueFailed(Instant now);

    List<Task> unreportedFailures(int limit);

    void markReported(UUID id, Instant failureAt, Instant reportedAt);

    /** A page of tasks for the GitHub change log, newest first. */
    TaskRunPage taskRuns(RunFilter filter, int page, int size);
}
