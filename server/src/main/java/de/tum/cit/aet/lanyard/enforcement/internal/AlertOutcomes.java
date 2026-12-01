package de.tum.cit.aet.lanyard.enforcement.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class AlertOutcomes {

    private final JobRunner jobs;

    private final ProvisioningCommands provisioning;

    private final AdminAlerts alerts;

    AlertOutcomes(JobRunner jobs, ProvisioningCommands provisioning, AdminAlerts alerts) {
        this.jobs = jobs;
        this.provisioning = provisioning;
        this.alerts = alerts;
    }

    @TransactionalEventListener
    void task(ProvisioningEvents.TaskChanged event) {
        provisioning.outcome(event.taskId()).ifPresent(alerts::task);
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.outcomes.interval:PT1M}")
    void catchUp() {
        jobs.run("alert-outcomes", () -> provisioning.unappliedOutcomes(500).forEach(alerts::task));
    }
}
