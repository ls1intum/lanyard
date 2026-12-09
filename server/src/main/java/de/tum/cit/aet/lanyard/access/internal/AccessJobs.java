package de.tum.cit.aet.lanyard.access.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.tum.cit.aet.lanyard.access.AccessActions;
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

    private final Notifications notifications;

    private final AccessActions actions;

    private final AccountRetention retention;

    AccessJobs(JobRunner jobs, ExpiryJob expiry, MembershipLifecycle lifecycle, ProvisioningCommands provisioning,
            ConductService conduct, Notifications notifications, AccessActions actions, AccountRetention retention) {
        this.retention = retention;
        this.notifications = notifications;
        this.actions = actions;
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

    @Scheduled(cron = "${lanyard.jobs.reminders.cron:0 0 7 * * *}", zone = "Europe/Berlin")
    void remind() {
        jobs.run("reminders", notifications::remind);
    }

    @Scheduled(cron = "${lanyard.jobs.digest.cron:0 0 8 * * MON}", zone = "Europe/Berlin")
    void digest() {
        jobs.run("expiring-members-digest", notifications::digest);
    }

    @Scheduled(cron = "${lanyard.jobs.grant-lapse.cron:0 15 * * * *}", zone = "Europe/Berlin")
    void lapseGrants() {
        jobs.run("direct-grant-lapse", actions::lapseGrants);
    }

    @Scheduled(cron = "${lanyard.jobs.account-retention.cron:0 0 5 * * *}", zone = "Europe/Berlin")
    void deleteInactiveAccounts() {
        jobs.run("account-retention", retention::run);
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
