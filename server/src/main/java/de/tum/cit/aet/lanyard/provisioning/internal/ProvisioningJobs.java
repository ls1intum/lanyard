package de.tum.cit.aet.lanyard.provisioning.internal;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class ProvisioningJobs {

    private final ProvisioningWorker worker;

    private final Tasks tasks;

    private final WebhookInbox inbox;

    private final JobRunner jobs;

    private final Set<Long> invitationWakeups = ConcurrentHashMap.newKeySet();

    ProvisioningJobs(ProvisioningWorker worker, Tasks tasks, WebhookInbox inbox, JobRunner jobs) {
        this.worker = worker;
        this.tasks = tasks;
        this.inbox = inbox;
        this.jobs = jobs;
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.provisioning.interval:PT1S}")
    void provision() {
        jobs.run("provisioning", () -> {
            for (int i = 0; i < 20 && worker.executeNext(); i++) {
                // The worker gives each task its own transaction.
            }
        });
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.webhook.interval:PT2S}")
    void deliveries() {
        jobs.run("github-deliveries", () -> {
            for (int i = 0; i < 20 && inbox.dispatchNext(); i++) {
                // Webhook responses are independent of processing.
            }
        });
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.invitation.interval:PT15M}")
    void invitations() {
        jobs.run("github-invitations", () -> tasks.invitations(null).forEach(worker::watch));
    }

    @TransactionalEventListener
    void membershipAdded(ProvisioningEvents.GitHubChanged event) {
        if ("organization".equals(event.event()) && "member_added".equals(event.action())) {
            invitationWakeups.add(event.orgId());
        }
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.webhook.interval:PT2S}")
    void watchFromWebhooks() {
        if (!invitationWakeups.isEmpty()) {
            jobs.run("github-invitations", () -> {
                for (long org : Set.copyOf(invitationWakeups)) {
                    invitationWakeups.remove(org);
                    tasks.invitations(org).forEach(worker::watch);
                }
            });
        }
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Europe/Berlin")
    void purge() {
        jobs.run("github-delivery-retention", inbox::purge);
        jobs.run("job-run-retention", jobs::purgeOldRuns);
    }
}
