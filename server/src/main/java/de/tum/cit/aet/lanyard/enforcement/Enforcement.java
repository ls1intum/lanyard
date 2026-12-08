package de.tum.cit.aet.lanyard.enforcement;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CleanupMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.EnforcementMode;

/** Access checks of each org: dry runs, enforcing runs, their findings and the mode switch (spec 010, PRJ-6). */
public interface Enforcement {

    enum Trigger {
        SCHEDULE, GITHUB_EVENT, MANUAL
    }

    enum RunStatus {
        RUNNING, COMPLETED, FAILED
    }

    enum FindingKind {
        UNKNOWN_TEAM, UNMANAGED_TEAM_ACCESS, TEAM_DRIFT, UNMANAGED_COLLABORATOR, OUTSIDE_COLLABORATOR,
        UNMANAGED_INVITATION, BASE_PERMISSION, ORG_OWNER, ORG_MEMBER_WITHOUT_PROJECT
    }

    enum FindingAction {
        REMOVED, ADDED, REPORTED, EXEMPTED, FAILED
    }

    enum SubjectType {
        TEAM, USER, ORG
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Run(UUID id, UUID organizationId, Trigger trigger, boolean dryRun, RunStatus status, Instant startedAt,
            Instant finishedAt, UUID startedBy, String error, Map<String, Integer> counts) {
    }

    /** {@code plannedAction} is the task type a finding leads to when enforcing, or {@code NONE}. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Finding(UUID id, UUID runId, FindingKind kind, SubjectType subjectType, Long subjectGithubId,
            String subjectName, String repository, String found, String plannedAction, FindingAction action,
            UUID exemptionId, UUID resourceId, UUID taskId) {
    }

    /** What switching to {@code ENFORCING} would do, from the latest dry run (spec 010 US2). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ModeChange(EnforcementMode mode, boolean applied, UUID dryRunId, Instant dryRunAt, int teamsToDelete,
            int peopleToRemove, int invitationsToCancel, int accessToRemove, URI baseSettingUrl) {
    }

    /** A person on the cleanup list: an org member without a pending or active membership (spec 011). */
    record CleanupEntry(long githubId, String login, boolean managedBefore, FindingAction action) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CleanupList(CleanupMode mode, UUID runId, Instant runAt, List<CleanupEntry> people) {
    }

    record CleanupModeChange(CleanupMode mode, boolean applied, int peopleToRemove) {
    }

    /** The {@code ORG_MEMBER_WITHOUT_PROJECT} findings of the latest completed run (spec 011 FR-003). */
    CleanupList cleanupList(UUID organization);

    /** Queues the removal from the org of people on the cleanup list; returns how many. */
    int removeFromOrg(UUID organization, List<Long> githubIds, UUID actor);

    CleanupModeChange changeCleanupMode(UUID organization, CleanupMode mode, boolean preview, UUID actor);

    /** Starts a run at once; {@code 409 run_in_progress} while another run of the org runs. */
    Run startRun(UUID organization, boolean dryRun, UUID actor);

    List<Run> runs(UUID organization);

    Run run(UUID id);

    List<Finding> findings(UUID run, FindingKind kind, FindingAction action);

    ModeChange changeMode(UUID organization, EnforcementMode mode, boolean preview, UUID actor);
}
