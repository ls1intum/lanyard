package de.tum.cit.aet.lanyard.organization.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class CatalogOutcomeJobs {

    private final JobRunner jobs;

    private final ProvisioningCommands provisioning;

    private final OrganizationOutcomes outcomes;

    CatalogOutcomeJobs(JobRunner jobs, ProvisioningCommands provisioning, OrganizationOutcomes outcomes) {
        this.jobs = jobs;
        this.provisioning = provisioning;
        this.outcomes = outcomes;
    }

    @TransactionalEventListener
    void task(ProvisioningEvents.TaskChanged event) {
        provisioning.outcome(event.taskId()).ifPresent(outcomes::apply);
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.outcomes.interval:PT1M}")
    void catchUp() {
        jobs.run("organization-outcomes", () -> provisioning.unappliedOutcomes(500).forEach(outcomes::apply));
    }
}
