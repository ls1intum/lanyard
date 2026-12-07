package de.tum.cit.aet.lanyard.organization.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.JobRunner;

/** The nightly owner read and the debounced read after {@code organization} webhooks (spec 007 FR-001). */
@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class OwnerJobs {

    private final JobRunner jobs;

    private final OwnerReads reads;

    OwnerJobs(JobRunner jobs, OwnerReads reads) {
        this.jobs = jobs;
        this.reads = reads;
    }

    @Scheduled(cron = "${lanyard.jobs.owners.cron:0 30 3 * * *}", zone = "Europe/Berlin")
    void nightly() {
        jobs.run("owner-read", reads::readAll);
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.owners.debounce-interval:PT1M}")
    void afterWebhooks() {
        reads.readStale();
    }
}
