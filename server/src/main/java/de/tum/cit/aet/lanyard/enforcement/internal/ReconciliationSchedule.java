package de.tum.cit.aet.lanyard.enforcement.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.enforcement.Enforcement.Trigger;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationState;
import de.tum.cit.aet.lanyard.organization.OrganizationEvents;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

/** Runs the access checks every night and 5 minutes after the last "GitHub changed" event of an org (FR-003). */
@Component
class ReconciliationSchedule {

    static final Duration DEBOUNCE = Duration.ofMinutes(5);

    private final Reconciliation reconciliation;

    private final OrganizationCatalog catalog;

    private final Clock clock;

    private final Map<UUID, Instant> changed = new ConcurrentHashMap<>();

    ReconciliationSchedule(Reconciliation reconciliation, OrganizationCatalog catalog, Clock clock) {
        this.reconciliation = reconciliation;
        this.catalog = catalog;
        this.clock = clock;
    }

    @EventListener
    public void githubChanged(ProvisioningEvents.GitHubChanged event) {
        catalog.organizations().stream().filter(
                org -> org.state() == OrganizationState.READY && catalog.githubOrg(org.id()).id() == event.orgId())
                .forEach(org -> changed.put(org.id(), clock.instant()));
    }

    /** A removed org gets no more runs (spec 017). */
    @EventListener
    public void organizationDeleted(OrganizationEvents.OrganizationDeleted event) {
        changed.remove(event.organizationId());
    }

    void purge() {
        reconciliation.purge();
    }

    void nightly() {
        catalog.organizations().stream().filter(org -> org.state() == OrganizationState.READY)
                .forEach(org -> reconciliation.runScheduled(org.id(), Trigger.SCHEDULE));
    }

    /** A run started by a webhook waits until the current run of the org ends. */
    void afterChanges() {
        Instant due = clock.instant().minus(DEBOUNCE);
        changed.forEach((org, at) -> {
            if (!at.isAfter(due) && reconciliation.runScheduled(org, Trigger.GITHUB_EVENT)) {
                changed.remove(org, at);
            }
        });
    }
}
