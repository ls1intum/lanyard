package de.tum.cit.aet.lanyard.enforcement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The GitHub change log for platform admins: the changes in the provisioning outbox with their attempts, errors and
 * retries (REQ-6, spec 006).
 */
public interface GitHubChanges {

    /** {@code ATTENTION} lists failed and retrying changes. */
    enum Filter {
        ATTENTION, FAILED, RETRYING, QUEUED, DONE, ALL
    }

    /** {@code RETRYING} is pending after an error: waiting for the next attempt, the installation or a rate limit. */
    enum State {
        FAILED, RETRYING, QUEUED, DONE
    }

    /**
     * {@code finishedAt} is when the change was done or last failed. {@code projectName} is empty once the project is
     * deleted.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record GitHubChange(UUID id, long position, String type, State state, String outcome, String failure, int attempts,
            String lastError, Instant nextAttemptAt, Instant finishedAt, Instant lastRequeuedAt, Instant lastReportedAt,
            String organizationLogin, String teamSlug, String repository, String githubLogin, UUID projectId,
            String projectName, UUID membershipId) {
    }

    record GitHubChangePage(List<GitHubChange> items, long total, int page, int size, long failed, long retrying,
            long queued, int maxAttempts) {
    }

    GitHubChangePage list(Filter filter, int page, int size);
}
