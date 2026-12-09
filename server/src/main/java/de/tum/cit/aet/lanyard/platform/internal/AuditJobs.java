package de.tum.cit.aet.lanyard.platform.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.JobRunner;

/** The nightly anonymization of GitHub people in old audit events (spec 019 FR-007). */
@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class AuditJobs {

    private final JobRunner jobs;

    private final AuditLog audit;

    AuditJobs(JobRunner jobs, AuditLog audit) {
        this.jobs = jobs;
        this.audit = audit;
    }

    @Scheduled(cron = "${lanyard.jobs.audit-retention.cron:0 15 5 * * *}", zone = "Europe/Berlin")
    void anonymize() {
        jobs.run("audit-retention", audit::anonymizeGitHubPeople);
    }
}
