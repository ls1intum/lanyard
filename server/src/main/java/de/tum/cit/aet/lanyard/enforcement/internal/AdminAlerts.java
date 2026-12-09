package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.PublicAddress;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
class AdminAlerts {

    private final AdminAlertRepository alerts;

    private final ProvisioningCommands tasks;

    private final OrganizationCatalog organizations;

    private final UserDirectory users;

    private final AccessWorkflow access;

    private final Notifier mail;

    private final PublicAddress address;

    private final Clock clock;

    private final ReconciliationFindingRepository findings;

    AdminAlerts(AdminAlertRepository alerts, ProvisioningCommands tasks, OrganizationCatalog organizations,
            UserDirectory users, AccessWorkflow access, Notifier mail, PublicAddress address, Clock clock,
            ReconciliationFindingRepository findings) {
        this.findings = findings;
        this.alerts = alerts;
        this.tasks = tasks;
        this.organizations = organizations;
        this.users = users;
        this.access = access;
        this.mail = mail;
        this.address = address;
        this.clock = clock;
    }

    @EventListener
    @Order(100)
    public void installation(ProvisioningEvents.InstallationChanged event) {
        if (!"verification_failed".equals(event.action())) {
            return;
        }
        var matching = organizations.organizations().stream().filter(org -> org.login().equalsIgnoreCase(event.login())
                && org.state() == OrganizationCatalog.OrganizationState.PROBLEM).findFirst();
        matching.ifPresent(org -> add("installation:" + org.id() + ":" + event.action() + ":" + clock.instant(),
                "The GitHub App is no longer usable in " + org.login(),
                "Lanyard paused GitHub changes in " + org.login()
                        + ". Ask a GitHub organization owner to check the installation. "
                        + "Then check the installation in Lanyard at " + address.path("/manage/platform/orgs")));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void task(Task candidate) {
        Type type = candidate.request().type();
        if (candidate.request().dedupeKey().startsWith("enf:")) {
            enforcementTask(candidate);
            return;
        }
        if (type != Type.REMOVE_MEMBER && type != Type.REMOVE_FROM_ORG) {
            return;
        }
        tasks.lockUnapplied(candidate.id()).ifPresent(task -> {
            if (task.result() != null && task.result().outcome() == Outcome.SKIPPED_OWNER) {
                var payload = task.request().payload();
                add("owner:" + task.id(), "An owner of " + payload.org().login() + " was not removed",
                        "The last Lanyard membership of @" + payload.user().login() + " ended. "
                                + "Review their owner access in " + payload.org().login() + " on GitHub.");
            }
            tasks.markApplied(task.id());
        });
    }

    /** A failed enforcement task fails its finding and is reported, for example an IdP-synced team (spec 010). */
    private void enforcementTask(Task candidate) {
        tasks.lockUnapplied(candidate.id()).ifPresent(task -> {
            if (task.status() == Status.FAILED) {
                findings.findByTaskId(task.id()).forEach(ReconciliationFinding::failed);
                var payload = task.request().payload();
                add("enforcement:" + task.id(), "An access check change failed in " + payload.org().login(),
                        task.request().type() + " failed: " + task.lastError());
            }
            tasks.markApplied(task.id());
        });
    }

    void conduct() {
        var health = access.conductHealth();
        if (health.firstAttemptAt() == null) {
            return;
        }
        Instant last = health.fetchedAt() == null ? health.firstAttemptAt() : health.fetchedAt();
        if (!clock.instant().isBefore(last.plus(Duration.ofHours(24)))) {
            add("conduct:" + LocalDate.now(clock.withZone(ZoneId.of("Europe/Berlin"))),
                    "The code of conduct page could not be fetched for 24 hours",
                    "Source: " + health.sourceUrl() + "\nLast successful fetch: "
                            + (health.fetchedAt() == null ? "No copy is available" : health.fetchedAt())
                            + "\nLast error: " + health.lastError());
        }
    }

    /** Warns once a day about orgs whose owners could not be read for 24 hours (spec 007, OD-702). */
    void owners() {
        var day = LocalDate.now(clock.withZone(ZoneId.of("Europe/Berlin")));
        organizations.organizations().stream().filter(org -> org.state() == OrganizationCatalog.OrganizationState.READY)
                .forEach(org -> {
                    var owners = organizations.owners(org.id());
                    if (!owners.current()) {
                        add("owners:" + org.id() + ":" + day, "The owners of " + org.login() + " could not be read",
                                "Lanyard could not read the owners of " + org.login()
                                        + " from GitHub for 24 hours. Org admins of this organization have no rights "
                                        + "in Lanyard until a read succeeds.\nLast successful read: "
                                        + (owners.readAt() == null ? "never" : owners.readAt())
                                        + "\nRead them again at " + address.path("/manage/platform/orgs/" + org.id()));
                    }
                });
    }

    void deliver() {
        var pending = alerts.findBySentAtIsNullOrderByKey();
        var admins = users.platformAdminContacts().stream()
                .map(user -> new Notifier.Recipient(user.name(), user.email())).distinct().toList();
        if (admins.isEmpty()) {
            return;
        }
        for (AdminAlert alert : pending) {
            mail.send(new Notifier.Message(admins, alert.subject(), alert.body()));
            alert.sent(clock.instant());
            alerts.save(alert);
        }
    }

    /**
     * Deletes alerts 30 days after they were sent, like other mails (spec 019 FR-006). Each key names one task, day or
     * moment, so a deleted alert is never added again.
     */
    int purge() {
        return alerts.deleteSentBefore(clock.instant().minus(FailureReports.RETENTION));
    }

    void add(String key, String subject, String body) {
        if (!alerts.existsById(key)) {
            alerts.save(new AdminAlert(key, subject, body));
        }
    }
}
