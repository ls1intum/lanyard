package de.tum.cit.aet.lanyard.access.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.identity.UserDirectory.NotificationKind;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.platform.MailOutbox;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.PublicAddress;
import de.tum.cit.aet.lanyard.platform.Settings;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

/**
 * Composes the mails of spec 016 and queues them in the caller's transaction. Recipients who switched a kind off,
 * or have no email address, get nothing (REQ-10, DD-39). No mail names the person who decided (REQ-5).
 */
@Component
class Notifications {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH);

    /** An invitation still unaccepted after this long gets one reminder (OD-1603). */
    static final Period INVITATION_REMINDER = Period.ofDays(3);

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final MembershipStore members;

    private final MembershipReminderRepository reminders;

    private final ProvisioningCommands provisioning;

    private final MailOutbox outbox;

    private final PublicAddress address;

    private final Settings settings;

    private final Clock clock;

    Notifications(UserDirectory users, OrganizationCatalog catalog, MembershipStore members,
            MembershipReminderRepository reminders, ProvisioningCommands provisioning, MailOutbox outbox,
            PublicAddress address, Settings settings, Clock clock) {
        this.users = users;
        this.catalog = catalog;
        this.members = members;
        this.reminders = reminders;
        this.provisioning = provisioning;
        this.outbox = outbox;
        this.address = address;
        this.settings = settings;
        this.clock = clock;
    }

    static String day(Instant exclusiveEnd) {
        return DAY.format(AccessDates.lastDay(exclusiveEnd));
    }

    /** The people who decide requests of a project: its active maintainers, else the org admins (spec 007). */
    List<UUID> deciders(OrganizationCatalog.Project project) {
        var maintainers = members.activeMaintainers(project.id(), clock.instant());
        return maintainers.isEmpty() ? catalog.orgAdminUsers(project.organizationId()) : maintainers;
    }

    void requestSent(OrganizationCatalog.Project project, UserDirectory.Account requester, boolean extension) {
        String who = requester.name() == null ? requester.tumId() : requester.name() + " (" + requester.tumId() + ")";
        send(deciders(project), NotificationKind.NEW_REQUEST,
                (extension ? "New extension request for " : "New access request for ") + project.name(),
                who + (extension ? " asks for more time in " : " asks for access to ") + project.name() + ".",
                "/manage/projects/" + project.id() + "/review");
    }

    void decided(UUID user, OrganizationCatalog.Project project, String subject, String text, String path) {
        send(List.of(user), NotificationKind.REQUEST_DECIDED, subject, text, path);
    }

    void grantLapsed(UUID grantor, OrganizationCatalog.Project project, UserDirectory.Account person) {
        send(List.of(grantor), NotificationKind.NEW_REQUEST, "A direct grant in " + project.name() + " lapsed",
                (person.name() == null ? person.tumId() : person.name()) + " did not accept the access you granted in "
                        + project.name() + " in time. You can grant it again.",
                "/manage/projects/" + project.id() + "/members");
    }

    void noMaintainer(OrganizationCatalog.Project project) {
        var recipients = new ArrayList<>(catalog.orgAdminUsers(project.organizationId()));
        users.platformAdminContacts().forEach(admin -> recipients.add(admin.id()));
        send(recipients, NotificationKind.NO_MAINTAINER, project.name() + " has no active maintainer",
                project.name() + " in " + project.organizationLogin()
                        + " has no active maintainer any more. Org admins still decide its requests; appoint a "
                        + "maintainer if the project continues.",
                "/manage/projects/" + project.id() + "/maintainers");
    }

    /**
     * Reminders before memberships end, once per offset and end (MEM-4, FR-003): the key holds the end, so a
     * membership that was extended is reminded again before its new end. One reminder for invitations that wait too
     * long. Runs daily.
     */
    @Transactional
    int remind() {
        Instant now = clock.instant();
        var offsets = settings.access().reminderOffsets().stream()
                .sorted(Comparator.comparing((Period period) -> now.atZone(AccessDates.BERLIN).plus(period))).toList();
        int sent = 0;
        if (!offsets.isEmpty()) {
            Instant horizon = now.atZone(AccessDates.BERLIN).plus(offsets.getLast()).toInstant();
            for (var member : members.activeEndingBetween(now, horizon)) {
                var due = offsets.stream().filter(
                        offset -> !member.endsAt().isAfter(now.atZone(AccessDates.BERLIN).plus(offset).toInstant()))
                        .map(offset -> offset + "@" + member.endsAt()).toList();
                // The smallest offset that applies decides; the larger ones are no longer worth a mail.
                String current = due.getFirst();
                if (reminders.existsById(new MembershipReminder.Key(member.id(), current))) {
                    continue;
                }
                due.stream().filter(key -> !reminders.existsById(new MembershipReminder.Key(member.id(), key)))
                        .forEach(key -> reminders.save(new MembershipReminder(member.id(), key, now)));
                remindEnd(member);
                sent++;
            }
        }
        for (var member : members.provisioning()) {
            var invited = provisioning.tasksOf(member.id()).stream()
                    .filter(task -> task.request().type() == Type.ADD_MEMBER && task.result() != null
                            && task.result().outcome() == Outcome.INVITED && task.outcomeAt() != null)
                    .reduce((first, last) -> last);
            if (invited.isEmpty()
                    || now.isBefore(
                            invited.get().outcomeAt().atZone(AccessDates.BERLIN).plus(INVITATION_REMINDER).toInstant())
                    || reminders.existsById(new MembershipReminder.Key(member.id(), "INVITATION"))) {
                continue;
            }
            reminders.save(new MembershipReminder(member.id(), "INVITATION", now));
            var project = catalog.project(member.project());
            send(List.of(member.user()), NotificationKind.INVITATION_PENDING,
                    "Accept your GitHub invitation for " + project.name(),
                    "GitHub sent you an invitation to " + project.organizationLogin() + " for " + project.name()
                            + ". Accept it while signed in to your linked GitHub account; GitHub withdraws it after "
                            + "7 days.",
                    "/access");
            sent++;
        }
        return sent;
    }

    private void remindEnd(MembershipStore.Member member) {
        var project = catalog.project(member.project());
        String end = day(member.endsAt());
        if (member.role() == Role.DEVELOPER) {
            send(List.of(member.user()), NotificationKind.ACCESS_ENDING,
                    "Your access to " + project.name() + " ends on " + end, "Your access to " + project.name()
                            + " ends on " + end + ". If you need more time, request an extension in Lanyard.",
                    "/access");
            return;
        }
        var person = users.get(member.user());
        String name = person.name() == null ? person.tumId() : person.name();
        send(List.of(member.user()), NotificationKind.APPOINTMENT_ENDING,
                "Your maintainer appointment for " + project.name() + " ends on " + end,
                "Your maintainer appointment for " + project.name() + " ends on " + end
                        + ". Ask an org admin or a platform admin to renew it if you keep maintaining the project.",
                "/manage/projects/" + project.id() + "/maintainers");
        var renewers = new ArrayList<>(catalog.orgAdminUsers(project.organizationId()));
        users.platformAdminContacts().forEach(admin -> renewers.add(admin.id()));
        renewers.remove(member.user());
        send(renewers, NotificationKind.APPOINTMENT_ENDING,
                "The maintainer appointment of " + name + " in " + project.name() + " ends on " + end,
                name + " maintains " + project.name() + " until " + end + ". Renew the appointment if needed.",
                "/manage/projects/" + project.id() + "/maintainers");
    }

    /**
     * The weekly digest: each maintainer gets one mail listing the developer memberships of their projects that end
     * within the largest reminder offset; org admins only for projects without a maintainer (DD-39, DD-44).
     */
    @Transactional
    int digest() {
        Instant now = clock.instant();
        var window = settings.access().reminderOffsets().stream()
                .max(Comparator.comparing(period -> now.atZone(AccessDates.BERLIN).plus(period))).orElse(null);
        if (window == null) {
            return 0;
        }
        Instant horizon = now.atZone(AccessDates.BERLIN).plus(window).toInstant();
        Map<UUID, List<MembershipStore.Member>> byProject = members.activeEndingBetween(now, horizon).stream()
                .filter(member -> member.role() == Role.DEVELOPER).collect(Collectors
                        .groupingBy(MembershipStore.Member::project, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, List<String>> lines = new LinkedHashMap<>();
        for (var entry : byProject.entrySet()) {
            var project = catalog.project(entry.getKey());
            var people = users.accounts(entry.getValue().stream().map(MembershipStore.Member::user).toList()).stream()
                    .collect(Collectors.toMap(UserDirectory.Account::id, account -> account));
            for (UUID recipient : deciders(project)) {
                var list = lines.computeIfAbsent(recipient, key -> new ArrayList<>());
                entry.getValue().stream().sorted(Comparator.comparing(MembershipStore.Member::endsAt))
                        .forEach(member -> {
                            var person = people.get(member.user());
                            String who = person == null ? ""
                                    : person.name() == null ? person.tumId()
                                            : person.name() + " (" + person.tumId() + ")";
                            list.add("- " + project.name() + ": " + who + ", until " + day(member.endsAt()));
                        });
            }
        }
        var allowed = users.recipients(lines.keySet(), NotificationKind.EXPIRING_MEMBERS_DIGEST);
        for (var contact : allowed) {
            var list = lines.get(contact.id());
            outbox.queue(new Notifier.Message(List.of(new Notifier.Recipient(contact.name(), contact.email())),
                    list.size() == 1 ? "1 membership ends soon" : list.size() + " memberships end soon",
                    "These memberships of your projects end soon:\n\n" + String.join("\n", list)
                            + "\n\nMembers can request an extension in Lanyard.\n\n" + address.path("/manage")));
        }
        return allowed.size();
    }

    private void send(Collection<UUID> recipients, NotificationKind kind, String subject, String text, String path) {
        Set<UUID> unique = new HashSet<>(recipients);
        if (unique.isEmpty()) {
            return;
        }
        var contacts = users.recipients(unique, kind).stream()
                .map(contact -> new Notifier.Recipient(contact.name(), contact.email())).distinct().toList();
        if (!contacts.isEmpty()) {
            outbox.queue(new Notifier.Message(contacts, subject, text + "\n\n" + address.path(path)));
        }
    }
}
