package de.tum.cit.aet.lanyard.enforcement.internal;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.PublicAddress;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;

@Component
class FailureReports {

    /** Who received a report is kept as long as the mail itself (spec 019, privacy policy). */
    static final Duration RETENTION = Duration.ofDays(30);

    private final FailureRecipientRepository sentTo;

    private final ProvisioningCommands tasks;

    private final UserDirectory users;

    private final AccessWorkflow access;

    private final OrganizationCatalog projects;

    private final Notifier mail;

    private final PublicAddress address;

    private final Clock clock;

    FailureReports(FailureRecipientRepository sentTo, ProvisioningCommands tasks, UserDirectory users,
            AccessWorkflow access, OrganizationCatalog projects, Notifier mail, PublicAddress address, Clock clock) {
        this.sentTo = sentTo;
        this.tasks = tasks;
        this.users = users;
        this.access = access;
        this.projects = projects;
        this.mail = mail;
        this.address = address;
        this.clock = clock;
    }

    private record Report(Notifier.Recipient recipient, List<Task> tasks) {
    }

    void send() {
        var failed = tasks.unreportedFailures(1000);
        var reports = new LinkedHashMap<String, Report>();
        var incomplete = new HashSet<UUID>();
        var admins = users.platformAdminContacts();
        for (Task task : failed) {
            var recipients = new ArrayList<>(admins);
            UUID project = task.request().projectId();
            if (project != null) {
                recipients.addAll(users.contacts(access.activeMaintainers(project)));
            }
            else if (task.request().dedupeKey()
                    .startsWith(TaskRequests.enforcementPrefix(task.request().payload().org()))) {
                // A failed access-check change goes to the org admins too (spec 010 edge cases).
                recipients
                        .addAll(users.contacts(projects.orgAdminUsersOfGitHubOrg(task.request().payload().org().id())));
            }
            if (recipients.isEmpty()) {
                incomplete.add(task.id());
                continue;
            }
            var sent = new HashSet<String>();
            sentTo.findByIdTaskIdAndIdFailedAt(task.id(), task.outcomeAt())
                    .forEach(recipient -> sent.add(recipient.recipient()));
            var addresses = new HashSet<String>();
            for (var recipient : recipients) {
                String email = recipient.email().toLowerCase(Locale.ROOT);
                if (addresses.add(email) && !sent.contains(email)) {
                    reports.computeIfAbsent(email,
                            key -> new Report(new Notifier.Recipient(recipient.name(), recipient.email()),
                                    new ArrayList<>()))
                            .tasks().add(task);
                }
            }
        }
        reports.forEach((email, report) -> {
            try {
                var body = new StringBuilder(
                        "Lanyard could not complete these changes on GitHub. It tries again daily while they fail.\n\n");
                report.tasks().forEach(task -> describe(body, task));
                body.append("\nOpen Lanyard: ").append(address.path("/manage"));
                int count = report.tasks().size();
                mail.send(new Notifier.Message(List.of(report.recipient()),
                        count == 1 ? "A GitHub change failed" : count + " GitHub changes failed", body.toString()));
                report.tasks().forEach(task -> sentTo.save(new FailureRecipient(task.id(), task.outcomeAt(), email)));
            }
            catch (MailException error) {
                report.tasks().forEach(task -> incomplete.add(task.id()));
                LoggerFactory.getLogger(FailureReports.class).warn("Could not send a GitHub failure report");
            }
        });
        failed.stream().filter(task -> !incomplete.contains(task.id()))
                .forEach(task -> tasks.markReported(task.id(), task.outcomeAt(), clock.instant()));
    }

    /**
     * Deletes the recipients of failures older than 30 days. A failure is marked reported once every recipient has it,
     * and a retry that fails again gets a new failure time, so the deleted rows are not needed to avoid a second mail.
     */
    int purge() {
        return sentTo.deleteFailedBefore(clock.instant().minus(RETENTION));
    }

    private void describe(StringBuilder mailBody, Task task) {
        var request = task.request();
        var payload = request.payload();
        // The project may have been deleted since the task was queued (PRJ-9).
        String project = request.projectId() == null ? ""
                : projects.findProject(request.projectId()).map(found -> found.name() + " ").orElse("");
        mailBody.append("- ").append(project).append("(").append(payload.org().login()).append(") ")
                .append(request.type().name().toLowerCase(Locale.ROOT).replace('_', ' '));
        if (payload.user() != null) {
            mailBody.append(" @").append(payload.user().login());
        }
        if (payload.team() != null) {
            mailBody.append(" / ").append(payload.team().slug());
        }
        mailBody.append("\n  Last error: ").append(task.lastError()).append("\n");
    }
}
