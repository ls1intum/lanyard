package de.tum.cit.aet.lanyard.access.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class AccessJobs {

    private final JobRunner jobs;

    private final ExpiryJob expiry;

    private final MembershipLifecycle lifecycle;

    private final ProvisioningCommands provisioning;

    private final ConductService conduct;

    AccessJobs(JobRunner jobs, ExpiryJob expiry, MembershipLifecycle lifecycle, ProvisioningCommands provisioning,
            ConductService conduct) {
        this.jobs = jobs;
        this.expiry = expiry;
        this.lifecycle = lifecycle;
        this.provisioning = provisioning;
        this.conduct = conduct;
    }

    @EventListener(ApplicationReadyEvent.class)
    void startup() {
        expire();
        refreshConduct();
    }

    @Scheduled(cron = "${lanyard.jobs.expiry.cron:0 0 * * * *}", zone = "Europe/Berlin")
    void expire() {
        expiry.run();
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.conduct.interval:PT1H}", initialDelayString = "${lanyard.jobs.conduct.interval:PT1H}")
    void refreshConduct() {
        jobs.run("conduct-refresh", conduct::refresh);
    }

    @TransactionalEventListener
    void task(ProvisioningEvents.TaskChanged event) {
        provisioning.outcome(event.taskId()).ifPresent(lifecycle::apply);
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.outcomes.interval:PT1M}")
    void catchUp() {
        jobs.run("membership-outcomes", () -> provisioning.unappliedOutcomes(500).forEach(lifecycle::apply));
    }
}
