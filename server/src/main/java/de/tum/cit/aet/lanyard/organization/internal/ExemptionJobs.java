package de.tum.cit.aet.lanyard.organization.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.JobRunner;

/** The nightly deletion of exemptions a year after they ended (spec 019 FR-005). */
@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class ExemptionJobs {

    private final JobRunner jobs;

    private final EnforcementSettings exemptions;

    ExemptionJobs(JobRunner jobs, EnforcementSettings exemptions) {
        this.jobs = jobs;
        this.exemptions = exemptions;
    }

    @Scheduled(cron = "${lanyard.jobs.exemption-retention.cron:0 10 5 * * *}", zone = "Europe/Berlin")
    void purge() {
        jobs.run("exemption-retention", exemptions::purgeExemptions);
    }
}
