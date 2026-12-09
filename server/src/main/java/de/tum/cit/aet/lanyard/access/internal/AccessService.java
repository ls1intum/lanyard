package de.tum.cit.aet.lanyard.access.internal;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.Settings;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

@Service
class AccessService implements AccessWorkflow {

    private final MembershipStore members;

    private final GrantStore grants;

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final PermissionCheck permissions;

    private final MembershipLifecycle lifecycle;

    private final ProvisioningCommands provisioning;

    private final ConductService conduct;

    private final Settings settings;

    private final Clock clock;

    private final AuditLog audit;

    private final URI githubWeb;

    private final MemberQueries memberQueries;

    private final Notifications notifications;

    AccessService(MembershipStore members, GrantStore grants, UserDirectory users, OrganizationCatalog catalog,
            PermissionCheck permissions, MembershipLifecycle lifecycle, ProvisioningCommands provisioning,
            ConductService conduct, Settings settings, Clock clock, AuditLog audit, MemberQueries memberQueries,
            Notifications notifications, @Value("${lanyard.github.web-url:https://github.com}") URI githubWeb) {
        this.memberQueries = memberQueries;
        this.notifications = notifications;
        this.members = members;
        this.grants = grants;
        this.users = users;
        this.catalog = catalog;
        this.permissions = permissions;
        this.lifecycle = lifecycle;
        this.provisioning = provisioning;
        this.conduct = conduct;
        this.settings = settings;
        this.clock = clock;
        this.audit = audit;
        this.githubWeb = githubWeb;
    }

    @Override
    @Transactional
    public Maintainer appoint(UUID id, String tumId, LocalDate day, Caller caller) {
        permissions.requireAppointment(caller, id);
        Instant end = appointmentEnd(day);
        catalog.lockProject(id);
        var project = catalog.project(id);
        var account = users.findOrCreatePlaceholder(tumId);
        if (caller.userId().equals(account.id())) {
            throw new DomainProblem(403, "own_appointment");
        }
        users.lock(account.id());
        if (members.open(id, account.id(), Role.MAINTAINER).isPresent()) {
            throw DomainProblem.conflict("already_maintainer");
        }
        UUID grant = grants.assign(account.id(), id, caller.userId(), end, false);
        UUID memberId = members.create(account.id(), project.organizationId(), id, grant, Role.MAINTAINER, end);
        grants.link(grant, memberId);
        var member = members.find(memberId).orElseThrow();
        lifecycle.queueAddition(member);
        append(caller, account.id(), "MAINTAINER_APPOINTED", project, memberId, null, day.toString(), null);
        return maintainer(member);
    }

    @Override
    public MaintainerCandidates maintainerCandidates(UUID project, String query, Caller caller) {
        catalog.project(project);
        permissions.requireAppointment(caller, project);
        var lookup = users.lookup(query);
        Set<UUID> maintainers = members.maintainers(project).stream().map(MembershipStore.Member::user)
                .collect(Collectors.toSet());
        var linked = users
                .accounts(lookup.people().stream().map(UserDirectory.Found::userId).filter(Objects::nonNull).toList())
                .stream().filter(account -> account.github() != null)
                .collect(Collectors.toMap(UserDirectory.Account::id, account -> account.github().login()));
        var people = lookup.people().stream().map(person -> {
            UUID user = person.userId();
            NotAppointable reason = user == null ? null
                    : user.equals(caller.userId()) ? NotAppointable.YOURSELF
                            : maintainers.contains(user) ? NotAppointable.ALREADY_MAINTAINER : null;
            return new MaintainerCandidate(person.tumId(), person.name(), person.email(), user != null,
                    user == null ? null : linked.get(user), reason);
        }).toList();
        return new MaintainerCandidates(people, lookup.directory());
    }

    @Override
    @Transactional
    public Maintainer renew(UUID project, UUID user, LocalDate day, Caller caller) {
        permissions.requireAppointment(caller, project);
        if (caller.userId().equals(user)) {
            throw new DomainProblem(403, "own_appointment");
        }
        Instant end = appointmentEnd(day);
        catalog.lockProject(project);
        users.lock(user);
        var member = openMaintainer(project, user);
        UUID grant = grants.assign(user, project, caller.userId(), end, true);
        grants.link(grant, member.id());
        members.renew(member.id(), grant, end);
        var updated = members.find(member.id()).orElseThrow();
        if (updated.status() == MembershipStatus.PROVISIONING) {
            lifecycle.queueAddition(updated);
        }
        append(caller, user, "MAINTAINER_RENEWED", catalog.project(project), member.id(),
                AccessDates.lastDay(member.endsAt()).toString(), day.toString(), null);
        return maintainer(updated);
    }

    @Override
    @Transactional
    public void remove(UUID project, UUID user, Caller caller) {
        permissions.requireAppointment(caller, project);
        if (caller.userId().equals(user)) {
            throw new DomainProblem(403, "own_appointment");
        }
        catalog.lockProject(project);
        users.lock(user);
        var member = openMaintainer(project, user);
        lifecycle.end(member, EndReason.REVOKED, caller.userId());
        append(caller, user, "MAINTAINER_REMOVED", catalog.project(project), member.id(), null, null, null);
    }

    private MembershipStore.Member openMaintainer(UUID project, UUID user) {
        return members.open(project, user, Role.MAINTAINER).orElseThrow(DomainProblem::notFound);
    }

    private Instant appointmentEnd(LocalDate day) {
        return AccessDates.appointmentEnd(day, clock, settings.access().maxAppointment());
    }

    @Override
    public List<Maintainer> maintainers(UUID project) {
        catalog.project(project);
        return members.maintainers(project).stream().map(this::maintainer).toList();
    }

    private Maintainer maintainer(MembershipStore.Member member) {
        var account = users.get(member.user());
        WaitingFor waiting = null;
        if (member.status() == MembershipStatus.PROVISIONING) {
            waiting = account.github() == null ? WaitingFor.SIGN_IN_AND_GITHUB_LINK
                    : catalog.target(member.project(), member.role()).isEmpty() ? WaitingFor.TEAM_SETUP
                            : addition(member.id())
                                    .filter(task -> task.result() != null && task.result().outcome() == Outcome.INVITED)
                                    .map(task -> WaitingFor.INVITATION_ACCEPTANCE).orElse(null);
        }
        return new Maintainer(member.user(), account.tumId(), account.name(),
                account.github() == null ? null : account.github().login(), member.status(),
                AccessDates.lastDay(member.endsAt()), waiting);
    }

    @Override
    public List<MaintainerRole> maintainerRoles(UUID user) {
        return members.forUser(user).stream()
                .filter(member -> member.role() == Role.MAINTAINER && member.status() != MembershipStatus.ENDED
                        && member.endsAt().isAfter(clock.instant()))
                .map(member -> new MaintainerRole(member.project(), catalog.project(member.project()).name(),
                        member.status(), member.endsAt()))
                .toList();
    }

    @Override
    public List<UUID> activeMaintainers(UUID project) {
        return members.activeMaintainers(project, clock.instant());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActiveMember> activeProjectMembers(UUID project) {
        catalog.project(project);
        var active = members.activeProjectMembers(project, clock.instant());
        var usersById = users
                .memberProfiles(active.stream().map(MembershipStore.ProjectMember::user).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(UserDirectory.MemberProfile::id, Function.identity()));
        return active.stream().flatMap(member -> {
            var profile = usersById.get(member.user());
            return profile == null ? Stream.empty()
                    : Stream.of(new ActiveMember(profile.tumId(), profile.name(), profile.email(), member.role()));
        }).sorted(Comparator.comparing(ActiveMember::tumId).thenComparing(ActiveMember::role)).toList();
    }

    @Override
    public List<String> maintainerNames(UUID project) {
        return activeMaintainers(project).stream().map(users::get).map(UserDirectory.Account::name)
                .filter(Objects::nonNull).filter(name -> !name.isBlank()).sorted().toList();
    }

    @Override
    public int memberCount(UUID project) {
        return members.count(project);
    }

    @Override
    public int openRequestCount(UUID project) {
        return grants.openCount(project);
    }

    @Override
    public int organizationMemberCount(UUID organization) {
        return members.countInOrg(organization);
    }

    @Override
    public OpenState openState(UUID id, boolean showReasons) {
        var project = catalog.project(id);
        var reasons = new ArrayList<NotOpenBecause>();
        if (!project.installationVerified()) {
            reasons.add(NotOpenBecause.INSTALLATION_NOT_VERIFIED);
        }
        if (project.setupState() != OrganizationCatalog.SetupState.READY) {
            reasons.add(NotOpenBecause.BEING_SET_UP);
        }
        // A linked org admin decides like a maintainer (spec 007 FR-008).
        if (activeMaintainers(id).isEmpty() && catalog.orgAdminUsers(project.organizationId()).isEmpty()) {
            reasons.add(NotOpenBecause.NO_MAINTAINER);
        }
        if (!project.acceptsRequests()) {
            reasons.add(NotOpenBecause.REQUESTS_SWITCHED_OFF);
        }
        return new OpenState(reasons.isEmpty(), showReasons ? List.copyOf(reasons) : null);
    }

    @Override
    public Conduct conduct() {
        return new Conduct(conduct.current(), null);
    }

    @Override
    public ConductHealth conductHealth() {
        return conduct.health();
    }

    @Override
    public AccessPeriods accessPeriods() {
        return new AccessPeriods(settings.access().durationPresets().stream().map(Period::toString).toList(),
                settings.access().maxDuration().toString(),
                settings.access().reminderOffsets().stream().map(Period::toString).toList());
    }

    /** An optional free text of at most 1,000 characters (spec 013 REQ-7). */
    static String justification(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        if (text.strip().length() > 1000) {
            throw new DomainProblem(400, "justification_too_long");
        }
        return text.strip();
    }

    private static void requireOnePeriod(Period duration, LocalDate endDate) {
        if ((duration == null) == (endDate == null)) {
            throw new DomainProblem(400, "duration_or_end_date", "Send either duration or endDate");
        }
    }

    @Override
    @Transactional
    public OwnRequest request(UUID id, String digest, Period duration, LocalDate endDate, String justification,
            Caller caller) {
        requireOnePeriod(duration, endDate);
        String reason = justification(justification);
        Instant end = null;
        if (duration != null) {
            AccessDates.preset(duration, settings.access().durationPresets());
        }
        else {
            end = AccessDates.customEnd(endDate, AccessDates.today(clock), settings.access().maxDuration());
        }
        catalog.lockProject(id);
        var project = catalog.project(id);
        users.lock(caller.userId());
        var user = users.get(caller.userId());
        if (user.github() == null) {
            throw DomainProblem.conflict("github_not_linked");
        }
        if (user.pictureConfirmedAt() == null) {
            throw DomainProblem.conflict("picture_not_confirmed");
        }
        if (!openState(id, false).open()) {
            throw DomainProblem.conflict("project_not_open");
        }
        if (grants.pending(user.id(), id)) {
            throw DomainProblem.conflict("request_open");
        }
        if (members.open(id, user.id(), Role.DEVELOPER).isPresent()) {
            throw DomainProblem.conflict("already_member");
        }
        if (members.activeMaintainer(id, user.id(), clock.instant())) {
            throw DomainProblem.conflict("already_maintainer");
        }
        // An owner already has full access to every repository of the org (spec 007 OD-701).
        if (permissions.isOrgAdmin(caller, project.organizationId())) {
            throw DomainProblem.conflict("already_has_access");
        }
        ConductText text = conduct.current();
        if (!text.sha256().equals(digest)) {
            throw DomainProblem.conflict("conduct_changed");
        }
        UUID grant = grants.request(user.id(), id, duration, end, reason, text);
        append(caller, user.id(), "REQUEST_SENT", project, grant, null, null, describe(duration, end));
        notifications.requestSent(project, user, false);
        return own(grants.get(grant));
    }

    @Override
    @Transactional
    public OwnRequest requestExtension(UUID id, String digest, Period duration, LocalDate endDate, String justification,
            Caller caller) {
        requireOnePeriod(duration, endDate);
        String reason = justification(justification);
        var initial = members.find(id).filter(member -> member.user().equals(caller.userId()))
                .orElseThrow(DomainProblem::notFound);
        catalog.lockProject(initial.project());
        users.lock(caller.userId());
        var member = members.find(id).orElseThrow(DomainProblem::notFound);
        if (member.role() != Role.DEVELOPER) {
            throw DomainProblem.conflict("not_developer");
        }
        if (member.status() != MembershipStatus.ACTIVE) {
            throw DomainProblem.conflict("membership_not_active");
        }
        if (grants.pending(member.user(), member.project())) {
            throw DomainProblem.conflict("request_open");
        }
        var project = catalog.project(member.project());
        // Switched-off requests still allow extensions (OD-801), but someone has to be able to decide them.
        if (activeMaintainers(project.id()).isEmpty() && catalog.orgAdminUsers(project.organizationId()).isEmpty()) {
            throw DomainProblem.conflict("not_open");
        }
        Instant end = AccessDates.extensionEnd(member.endsAt(),
                duration == null ? null : AccessDates.preset(duration, settings.access().durationPresets()), endDate,
                AccessDates.today(clock), settings.access().maxDuration());
        ConductText text = conduct.current();
        if (!text.sha256().equals(digest)) {
            throw DomainProblem.conflict("conduct_changed");
        }
        UUID grant = grants.extension(member.user(), project.id(), member.id(), end, reason, text);
        notifications.requestSent(project, users.get(member.user()), true);
        append(caller, member.user(), "EXTENSION_REQUESTED", project, grant, member.endsAt().toString(), end.toString(),
                describe(duration, end));
        return own(grants.get(grant));
    }

    @Override
    public List<OwnRequest> ownRequests(Caller caller) {
        return grants.own(caller.userId()).stream().map(this::own).toList();
    }

    @Override
    public OwnRequest ownRequest(UUID id, Caller caller) {
        var grant = grants.request(id, false);
        if (!grant.user().equals(caller.userId())) {
            throw DomainProblem.notFound();
        }
        return own(grant);
    }

    @Override
    public List<ReviewItem> review(UUID project, RequestStatus status, Caller caller) {
        catalog.project(project);
        permissions.requireReview(caller, project);
        return grants.review(project, status).stream().map(this::review).toList();
    }

    @Override
    @Transactional
    public ReviewItem approve(UUID id, boolean confirmed, LocalDate endDate, Caller caller) {
        var grant = decision(id, caller);
        if (!confirmed) {
            throw DomainProblem.invalid("picture_not_confirmed");
        }
        var project = catalog.project(grant.project());
        if (!project.ready()) {
            throw DomainProblem.conflict("project_not_ready");
        }
        Instant end = approvedEnd(grant, endDate);
        if (grant.kind() == AccessGrant.Kind.RENEW) {
            approveExtension(grant, end, endDate != null, project, caller);
            return review(grants.get(id));
        }
        grants.decide(id, caller.userId(), RequestStatus.APPROVED, null);
        if (endDate != null) {
            grants.fixEnd(id, end);
        }
        UUID member = members.create(grant.user(), project.organizationId(), project.id(), id, Role.DEVELOPER, end);
        grants.link(id, member);
        lifecycle.queueAddition(members.find(member).orElseThrow());
        append(caller, grant.user(), "REQUEST_APPROVED", project, id, "PENDING", "APPROVED",
                describe(end == null ? grant.duration() : null, end));
        notifications.decided(grant.user(), project, "Your access request was approved",
                "Your request for access to " + project.name() + " was approved. Lanyard now adds you to the GitHub "
                        + "team, or GitHub sends you an invitation to accept.",
                "/access");
        return review(grants.get(id));
    }

    /**
     * The end an approval gives: the approval's end date within the cap of the request day, else the requested fixed
     * end, else null for a preset counted from joining (spec 008 FR-006, US2, US5).
     */
    private Instant approvedEnd(GrantStore.Grant grant, LocalDate endDate) {
        if (endDate != null) {
            if (!endDate.isAfter(AccessDates.today(clock))) {
                throw DomainProblem.invalid("end_date_passed");
            }
            return AccessDates.customEnd(endDate, AccessDates.day(grant.requestedAt()),
                    settings.access().maxDuration());
        }
        if (grant.endsAt() != null && !grant.endsAt().isAfter(clock.instant())) {
            throw DomainProblem.invalid("end_date_passed");
        }
        return grant.endsAt();
    }

    /**
     * An extension of an active membership moves its end without a GitHub change; one of a membership that ended in
     * the meantime creates a new membership, provisioned like a new one (DD-37).
     */
    private void approveExtension(GrantStore.Grant grant, Instant end, boolean changed,
            OrganizationCatalog.Project project, Caller caller) {
        var member = members.find(grant.membership()).orElseThrow(DomainProblem::notFound);
        if (member.status() == MembershipStatus.ACTIVE) {
            // A shorter access is a revocation, not an extension (OD-803).
            if (!end.isAfter(member.endsAt())) {
                throw DomainProblem.invalid("end_date_out_of_range");
            }
            decideExtension(grant, end, changed, project, caller);
            members.renew(member.id(), grant.id(), end);
            append(caller, grant.user(), "MEMBERSHIP_EXTENDED", project, member.id(), member.endsAt().toString(),
                    end.toString(), null);
            return;
        }
        if (member.status() != MembershipStatus.ENDED
                || members.open(project.id(), grant.user(), Role.DEVELOPER).isPresent()) {
            throw DomainProblem.conflict("already_member");
        }
        decideExtension(grant, end, changed, project, caller);
        UUID created = members.create(grant.user(), project.organizationId(), project.id(), grant.id(), Role.DEVELOPER,
                end);
        lifecycle.queueAddition(members.find(created).orElseThrow());
    }

    private void decideExtension(GrantStore.Grant grant, Instant end, boolean changed,
            OrganizationCatalog.Project project, Caller caller) {
        grants.decide(grant.id(), caller.userId(), RequestStatus.APPROVED, null);
        if (changed) {
            grants.fixEnd(grant.id(), end);
        }
        append(caller, grant.user(), "EXTENSION_APPROVED", project, grant.id(), "PENDING", "APPROVED",
                describe(null, end));
        notifications.decided(grant.user(), project, "Your extension was approved",
                "Your access to " + project.name() + " now lasts until " + Notifications.day(end) + ".", "/access");
    }

    @Override
    @Transactional
    public ReviewItem reject(UUID id, String comment, Caller caller) {
        var grant = decision(id, caller);
        if (comment == null || comment.isBlank() || comment.strip().length() > 500) {
            throw DomainProblem.invalid("comment_required");
        }
        grants.decide(id, caller.userId(), RequestStatus.REJECTED, comment.strip());
        var project = catalog.project(grant.project());
        append(caller, grant.user(), grant.kind() == AccessGrant.Kind.RENEW ? "EXTENSION_REJECTED" : "REQUEST_REJECTED",
                project, id, "PENDING", "REJECTED", comment.strip());
        notifications.decided(grant.user(), project,
                grant.kind() == AccessGrant.Kind.RENEW ? "Your extension was rejected"
                        : "Your access request was rejected",
                "Your " + (grant.kind() == AccessGrant.Kind.RENEW ? "extension request" : "request for access") + " to "
                        + project.name() + " was rejected.\n\nComment:\n" + comment.strip(),
                "/requests/" + id);
        return review(grants.get(id));
    }

    private GrantStore.Grant decision(UUID id, Caller caller) {
        var initial = grants.request(id, false);
        catalog.lockProject(initial.project());
        // Expiry and revocation serialize on the maintainer's user row.
        Stream.of(caller.userId(), initial.user()).distinct().sorted().forEach(users::lock);
        permissions.requireDecision(caller, initial.project(), initial.user());
        var current = grants.request(id, true);
        if (current.status() != RequestStatus.PENDING) {
            throw new DomainProblem(409, "not_pending", current.status().name());
        }
        return current;
    }

    private OwnRequest own(GrantStore.Grant grant) {
        return new OwnRequest(grant.id(), grant.project(), catalog.project(grant.project()).name(), kind(grant),
                grant.status(), grant.requestedAt(), grant.decidedAt(), grant.rejectionComment(), period(grant),
                grant.duration() == null ? null : grant.duration().toString(),
                grant.endsAt() == null ? null : AccessDates.lastDay(grant.endsAt()), grant.membership(),
                currentEnd(grant), grant.justification());
    }

    private ReviewItem review(GrantStore.Grant grant) {
        var user = users.get(grant.user());
        var github = user.github();
        var requester = new Requester(user.id(), user.name(), user.tumId(), github.id(), github.login(),
                github.avatarUrl(), githubWeb.resolve("/" + github.login()), user.offboardedAt());
        LocalDate latest = AccessDates.day(grant.requestedAt()).plus(settings.access().maxDuration());
        return new ReviewItem(grant.id(), kind(grant), grant.status(), grant.requestedAt(), requester, period(grant),
                grant.duration() == null ? null : grant.duration().toString(),
                grant.endsAt() == null ? null : AccessDates.lastDay(grant.endsAt()), latest, currentEnd(grant),
                grants.acceptedAt(grant.id()), grant.rejectionComment(), grant.justification(),
                otherMemberships(grant.user(), grant.project()));
    }

    /** The requester's memberships, newest first, without audit details (OVW-4). */
    private List<OtherMembership> otherMemberships(UUID user, UUID project) {
        return members.forUser(user).stream().map(member -> {
            var data = catalog.project(member.project());
            return new OtherMembership(data.id(), data.name(), data.organizationLogin(), member.role(), member.status(),
                    member.startsAt(), member.endsAt(), member.endedAt(), member.endReason(),
                    member.project().equals(project));
        }).toList();
    }

    @Override
    public Set<Long> formerMembers(UUID organization) {
        var open = members.openInOrg(organization).stream().map(MembershipStore.Member::user)
                .collect(Collectors.toSet());
        var former = members.endedInOrg(organization).stream().map(MembershipStore.Member::user)
                .filter(user -> !open.contains(user)).collect(Collectors.toSet());
        return users.accounts(former).stream().filter(account -> account.github() != null)
                .map(account -> Long.parseLong(account.github().id())).collect(Collectors.toSet());
    }

    private static GrantKind kind(GrantStore.Grant grant) {
        return grant.kind() == AccessGrant.Kind.RENEW ? GrantKind.RENEW : GrantKind.NEW;
    }

    /** The end of the membership an extension is for, as it is now. */
    private Instant currentEnd(GrantStore.Grant grant) {
        if (grant.kind() != AccessGrant.Kind.RENEW || grant.membership() == null) {
            return null;
        }
        return members.find(grant.membership()).map(MembershipStore.Member::endsAt).orElse(null);
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH);

    private static String period(GrantStore.Grant grant) {
        if (grant.duration() != null) {
            return period(grant.duration());
        }
        return "until " + DAY.format(AccessDates.lastDay(grant.endsAt()));
    }

    private static String describe(Period duration, Instant end) {
        return duration != null ? "duration=" + duration : "endDate=" + AccessDates.lastDay(end);
    }

    private static String period(Period duration) {
        var parts = new ArrayList<String>();
        long months = duration.toTotalMonths();
        int days = duration.getDays();
        if (months > 0) {
            parts.add(months + (months == 1 ? " month" : " months"));
        }
        if (days > 0) {
            parts.add(days + (days == 1 ? " day" : " days"));
        }
        return String.join(" and ", parts) + " from the day you join the team on GitHub";
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpectedMember> expectedTeamMembers(UUID organization) {
        var open = members.openInOrg(organization);
        var accounts = users.accounts(open.stream().map(MembershipStore.Member::user).distinct().toList()).stream()
                .filter(account -> account.github() != null)
                .collect(Collectors.toMap(UserDirectory.Account::id, Function.identity()));
        return open.stream().filter(member -> accounts.containsKey(member.user())).map(member -> {
            var github = accounts.get(member.user()).github();
            return new ExpectedMember(member.project(), member.role(), Long.parseLong(github.id()), github.login(),
                    member.status());
        }).toList();
    }

    @Override
    public MemberPage memberships(MemberFilter filter) {
        return memberQueries.find(filter);
    }

    @Override
    public List<OwnMembership> ownMemberships(Caller caller) {
        return members.forUser(caller.userId()).stream().map(this::own).toList();
    }

    private OwnMembership own(MembershipStore.Member member) {
        var project = catalog.project(member.project());
        var task = addition(member.id());
        GitHubState state = switch (member.status()) {
            case ACTIVE -> GitHubState.IN_TEAM;
            case ENDED -> member.endReason() == EndReason.INVITATION_EXPIRED
                    || member.endReason() == EndReason.PROVISIONING_FAILED ? GitHubState.FAILED
                            : removalState(member.id());
            case PROVISIONING -> task.map(value -> value.status() == Status.FAILED ? GitHubState.FAILED
                    : value.result() != null && value.result().outcome() == Outcome.INVITED
                            ? GitHubState.INVITATION_SENT
                            : GitHubState.QUEUED)
                    .orElse(GitHubState.QUEUED);
        };
        String org = project.organizationLogin();
        String slug = catalog.target(member.project(), member.role()).map(target -> target.team().slug()).orElse("");
        URI invitation = state == GitHubState.INVITATION_SENT ? githubWeb.resolve("/orgs/" + org + "/invitation")
                : null;
        return new OwnMembership(member.id(), project.id(), project.name(), member.role(), member.status(),
                member.startsAt(), member.endsAt(), member.endedAt(), member.endReason(),
                new GitHubMembership(state, org, slug, invitation));
    }

    private GitHubState removalState(UUID membership) {
        return provisioning.tasksOf(membership).stream().filter(task -> task.request().type() == Type.REMOVE_MEMBER)
                .reduce((left, right) -> right).map(task -> switch (task.status()) {
                    case PENDING -> GitHubState.QUEUED;
                    case FAILED -> GitHubState.FAILED;
                    case DONE -> GitHubState.REMOVED;
                }).orElse(GitHubState.REMOVED);
    }

    private Optional<Task> addition(UUID membership) {
        return provisioning.tasksOf(membership).stream().filter(task -> task.request().type() == Type.ADD_MEMBER)
                .reduce((first, last) -> last);
    }

    private void append(Caller caller, UUID user, String action, OrganizationCatalog.Project project, UUID subject,
            String oldValue, String newValue, String details) {
        audit.append(new AuditLog.Event(caller.userId(), user, action, project.organizationId(), project.id(),
                subject.toString(), oldValue, newValue, details));
    }
}
