package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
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

    AdminAlerts(AdminAlertRepository alerts, ProvisioningCommands tasks, OrganizationCatalog organizations,
            UserDirectory users, AccessWorkflow access, Notifier mail, PublicAddress address, Clock clock) {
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

    private void add(String key, String subject, String body) {
        if (!alerts.existsById(key)) {
            alerts.save(new AdminAlert(key, subject, body));
        }
    }
}
