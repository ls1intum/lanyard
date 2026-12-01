package de.tum.cit.aet.lanyard.provisioning;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Queues GitHub changes in the provisioning outbox and reports their outcome. */
public interface ProvisioningCommands {

    enum Type {
        ADD_MEMBER, REMOVE_MEMBER, REMOVE_FROM_ORG, CREATE_TEAM, SET_TEAM_REPO_ROLE, REMOVE_TEAM_REPO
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

    record Payload(Org org, Team team, Repo repo, User user, String name, String description, Long parentTeamId,
            String permission, Long invitationId) {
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

    record GitHubOrg(long id, String login) {
    }

    record Installation(long id, long accountId, String accountType, String repositorySelection, boolean suspended,
            Map<String, String> permissions) {
    }

    UUID queue(TaskRequest request);

    boolean cancelPending(String key);

    List<Task> tasksOf(UUID membershipId);

    List<Task> unappliedOutcomes(int limit);

    Optional<Task> outcome(UUID taskId);

    Optional<Task> lockUnapplied(UUID taskId);

    void markApplied(UUID taskId);

    GitHubOrg resolveOrg(String login);

    Optional<Installation> findOrgInstallation(String orgLogin);

    List<Repo> listRepositories(long installationId);

    Optional<Team> findTeam(long installationId, String orgLogin, String slug);

    void registerInstallation(long installationId, long orgId, String login);

    void pauseInstallation(long installationId, long orgId);

    int requeueFailed(Instant now);

    List<Task> unreportedFailures(int limit);

    void markReported(UUID id, Instant failureAt, Instant reportedAt);
}
