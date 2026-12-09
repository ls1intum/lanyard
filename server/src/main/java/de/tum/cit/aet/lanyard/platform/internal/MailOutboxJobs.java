package de.tum.cit.aet.lanyard.platform.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.platform.MailOutbox;

@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class MailOutboxJobs {

    private final JobRunner jobs;

    private final MailOutbox outbox;

    MailOutboxJobs(JobRunner jobs, MailOutbox outbox) {
        this.jobs = jobs;
        this.outbox = outbox;
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.mail.interval:PT1M}")
    void deliver() {
        jobs.run("mail-outbox", outbox::deliverDue);
    }

    @Scheduled(cron = "${lanyard.jobs.mail-retention.cron:0 45 4 * * *}", zone = "Europe/Berlin")
    void purge() {
        jobs.run("mail-retention", outbox::purge);
    }
}
