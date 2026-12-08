package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnMembership;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnRequest;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.access.AccessActions;
import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.Settings;

@Service
class AccessActionsService implements AccessActions {

    private final MembershipStore members;

    private final GrantStore grants;

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final PermissionCheck permissions;

    private final MembershipLifecycle lifecycle;

    private final ConductService conduct;

    private final Notifications notifications;

    private final AccessWorkflow access;

    private final Settings settings;

    private final AuditLog audit;

    private final Clock clock;

    AccessActionsService(MembershipStore members, GrantStore grants, UserDirectory users, OrganizationCatalog catalog,
            PermissionCheck permissions, MembershipLifecycle lifecycle, ConductService conduct,
            Notifications notifications, AccessWorkflow access, Settings settings, AuditLog audit, Clock clock) {
        this.members = members;
        this.grants = grants;
        this.users = users;
        this.catalog = catalog;
        this.permissions = permissions;
        this.lifecycle = lifecycle;
        this.conduct = conduct;
        this.notifications = notifications;
        this.access = access;
        this.settings = settings;
        this.audit = audit;
        this.clock = clock;
    }

    // Offboarding (spec 012, DD-40)

    @Override
    public List<Person> people(String query, Caller caller) {
        permissions.requirePlatformAdmin(caller);
        if (query == null || query.strip().length() < 2) {
            return List.of();
        }
        return users.accounts(users.search(query.strip())).stream().limit(50)
                .map(account -> new Person(account.id(), account.tumId(), account.name(), account.email(),
                        account.github() == null ? null : account.github().login(), account.lastSignInAt(),
                        account.offboardedAt(), account.offboarded(), members.openForUser(account.id()).size()))
                .toList();
    }

    @Override
    @Transactional
    public Offboarding offboard(UUID user, boolean preview, Caller caller) {
        permissions.requirePlatformAdmin(caller);
        if (caller.userId().equals(user)) {
            throw DomainProblem.conflict("own_offboarding");
        }
        users.get(user);
        var open = members.openForUser(user);
        var memberships = open.stream().map(member -> new OffboardedMembership(member.id(), member.project(),
                catalog.project(member.project()).name(), member.role())).toList();
        var openGrants = grants.open(user);
        if (preview) {
            return new Offboarding(false, memberships, openGrants.size());
        }
        open.stream().map(MembershipStore.Member::project).distinct().sorted().forEach(catalog::lockProject);
        users.lock(user);
        users.markOffboarded(user);
        for (var grant : grants.open(user)) {
            grants.close(grant.id(), RequestStatus.CANCELLED);
        }
        for (var candidate : members.openForUser(user)) {
            members.find(candidate.id())
                    .ifPresent(member -> lifecycle.end(member, EndReason.OFFBOARDED, caller.userId(), true));
        }
        audit.append(new AuditLog.Event(caller.userId(), user, "USER_OFFBOARDED", null, null, user.toString(), null,
                null, "memberships=" + memberships.size() + " grants=" + openGrants.size()));
        return new Offboarding(true, memberships, openGrants.size());
    }

    // Unlinking a GitHub account (spec 018, ACC-3)

    @Override
    @Transactional
    public void unlinkGitHub(UUID user, Caller caller) {
        permissions.requirePlatformAdmin(caller);
        if (caller.userId().equals(user)) {
            throw DomainProblem.conflict("own_unlink");
        }
        users.get(user);
        users.lock(user);
        if (!members.openForUser(user).isEmpty() || !grants.open(user).isEmpty()) {
            throw DomainProblem.conflict("open_access");
        }
        var github = users.unlinkGitHub(user);
        audit.append(new AuditLog.Event(caller.userId(), user, "GITHUB_UNLINKED", null, null, github.login(),
                github.id() + ":" + github.login(), null, null));
    }

    // Revocation and withdrawal (spec 013)

    @Override
    @Transactional
    public void revoke(UUID id, String comment, Caller caller) {
        var initial = members.find(id).orElseThrow(DomainProblem::notFound);
        permissions.requireRevocation(caller, initial.project());
        if (initial.role() != Role.DEVELOPER) {
            throw DomainProblem.conflict("not_developer");
        }
        String text = comment == null || comment.isBlank() ? null : comment.strip();
        if (text != null && text.length() > 500) {
            throw DomainProblem.invalid("comment_too_long");
        }
        catalog.lockProject(initial.project());
        users.lock(initial.user());
        var member = members.find(id).orElseThrow(DomainProblem::notFound);
        if (member.status() == MembershipStatus.ENDED) {
            throw DomainProblem.conflict("membership_ended");
        }
        grants.pendingExtension(member.id()).ifPresent(grant -> grants.close(grant.id(), RequestStatus.CANCELLED));
        lifecycle.end(member, EndReason.REVOKED, caller.userId());
        var project = catalog.project(member.project());
        audit.append(new AuditLog.Event(caller.userId(), member.user(), "MEMBERSHIP_REVOKED", project.organizationId(),
                project.id(), member.id().toString(), null, null, text));
        notifications.decided(member.user(), project, "Your access to " + project.name() + " was revoked",
                "Your access to " + project.name() + " ended early. Lanyard removes you from the GitHub team."
                        + (text == null ? "" : "\n\nComment:\n" + text),
                "/access");
    }

    @Override
    @Transactional
    public OwnRequest withdraw(UUID id, Caller caller) {
        var grant = grants.request(id, false);
        if (!grant.user().equals(caller.userId())) {
            throw DomainProblem.notFound();
        }
        var current = grants.request(id, true);
        if (current.status() != RequestStatus.PENDING) {
            throw new DomainProblem(409, "not_pending", current.status().name());
        }
        grants.close(id, RequestStatus.WITHDRAWN);
        var project = catalog.project(current.project());
        audit.append(new AuditLog.Event(caller.userId(), caller.userId(), "REQUEST_WITHDRAWN", project.organizationId(),
                project.id(), id.toString(), "PENDING", "WITHDRAWN", null));
        return access.ownRequest(id, caller);
    }

    // Direct grants and direct extensions (spec 014, DD-36, DD-43)

    @Override
    public List<Candidate> grantCandidates(UUID project, String query, Caller caller) {
        catalog.project(project);
        permissions.requireMaintainer(caller, project);
        if (query == null || query.strip().length() < 2) {
            return List.of();
        }
        var ids = users.search(query.strip());
        return users.accounts(ids).stream().filter(account -> candidate(account, project, caller)).limit(20)
                .map(account -> new Candidate(account.id(), account.name(), account.tumId(), account.github().login(),
                        account.github().avatarUrl()))
                .toList();
    }

    /** Signed in, GitHub linked, a membership before, and nothing open in this project (REQ-9). */
    private boolean candidate(UserDirectory.Account account, UUID project, Caller caller) {
        return account.github() != null && account.lastSignInAt() != null && !account.offboarded()
                && !account.id().equals(caller.userId()) && members.anyForUser(account.id())
                && !grants.pending(account.id(), project) && !grants.waiting(account.id(), project)
                && members.open(project, account.id(), Role.DEVELOPER).isEmpty();
    }

    @Override
    @Transactional
    public DirectGrant grantDirectly(UUID id, UUID user, Period duration, LocalDate endDate, String reason,
            Caller caller) {
        var project = catalog.project(id);
        permissions.requireMaintainer(caller, id);
        if ((duration == null) == (endDate == null)) {
            throw new DomainProblem(400, "duration_or_end_date", "Send either duration or endDate");
        }
        String why = reason(reason);
        Instant end = null;
        if (duration != null) {
            AccessDates.preset(duration, settings.access().durationPresets());
        }
        else {
            end = AccessDates.customEnd(endDate, AccessDates.today(clock), settings.access().maxDuration());
        }
        catalog.lockProject(id);
        users.lock(user);
        var account = users.get(user);
        if (!candidate(account, id, caller)) {
            throw DomainProblem.conflict("not_a_candidate");
        }
        UUID grant = grants.direct(user, id, caller.userId(), duration, end, why);
        audit.append(new AuditLog.Event(caller.userId(), user, "DIRECT_GRANT_CREATED", project.organizationId(), id,
                grant.toString(), null, null, why));
        notifications.decided(user, project, "You were granted access to " + project.name(),
                "You were granted access to " + project.name()
                        + ". Sign in to Lanyard and accept the code of conduct; the GitHub invitation follows.",
                "/access");
        return view(grants.get(grant));
    }

    private static String reason(String reason) {
        if (reason == null || reason.isBlank() || reason.strip().length() > 500) {
            throw DomainProblem.invalid("reason_required");
        }
        return reason.strip();
    }

    @Override
    public List<DirectGrant> directGrants(UUID project, Caller caller) {
        catalog.project(project);
        permissions.requireReview(caller, project);
        return grants.waitingIn(project).stream().map(this::view).toList();
    }

    @Override
    public List<DirectGrant> waitingGrants(Caller caller) {
        return grants.waitingFor(caller.userId()).stream().map(this::view).toList();
    }

    @Override
    @Transactional
    public OwnMembership acceptGrant(UUID id, String digest, Caller caller) {
        var initial = grants.get(id);
        if (!initial.user().equals(caller.userId())) {
            throw DomainProblem.notFound();
        }
        catalog.lockProject(initial.project());
        users.lock(caller.userId());
        grants.lock(id);
        var grant = grants.get(id);
        if (!grant.awaitsAcceptance() || grant.status() != RequestStatus.APPROVED) {
            throw DomainProblem.conflict("not_waiting");
        }
        if (!clock.instant().isBefore(expiry(grant))) {
            throw DomainProblem.conflict("grant_lapsed");
        }
        var user = users.get(caller.userId());
        if (user.github() == null) {
            throw DomainProblem.conflict("github_not_linked");
        }
        if (user.pictureConfirmedAt() == null) {
            throw DomainProblem.conflict("picture_not_confirmed");
        }
        var text = conduct.current();
        if (!text.sha256().equals(digest)) {
            throw DomainProblem.conflict("conduct_changed");
        }
        if (members.open(grant.project(), grant.user(), Role.DEVELOPER).isPresent()) {
            throw DomainProblem.conflict("already_member");
        }
        var project = catalog.project(grant.project());
        UUID member = members.create(grant.user(), project.organizationId(), project.id(), id, Role.DEVELOPER,
                grant.endsAt());
        grants.acceptDirect(id, member, text);
        lifecycle.queueAddition(members.find(member).orElseThrow());
        audit.append(new AuditLog.Event(caller.userId(), caller.userId(), "DIRECT_GRANT_ACCEPTED",
                project.organizationId(), project.id(), id.toString(), null, null, null));
        return access.ownMemberships(caller).stream().filter(own -> own.id().equals(member)).findFirst().orElseThrow();
    }

    @Override
    @Transactional
    public void cancelGrant(UUID id, Caller caller) {
        var grant = grants.get(id);
        permissions.requireMaintainer(caller, grant.project());
        grants.lock(id);
        var current = grants.get(id);
        if (!current.awaitsAcceptance() || current.status() != RequestStatus.APPROVED) {
            throw DomainProblem.conflict("not_waiting");
        }
        grants.close(id, RequestStatus.CANCELLED);
        var project = catalog.project(current.project());
        audit.append(new AuditLog.Event(caller.userId(), current.user(), "DIRECT_GRANT_CANCELLED",
                project.organizationId(), project.id(), id.toString(), null, null, null));
    }

    @Override
    @Transactional
    public void extendDirectly(UUID id, LocalDate endDate, String reason, Caller caller) {
        var initial = members.find(id).orElseThrow(DomainProblem::notFound);
        permissions.requireMaintainer(caller, initial.project());
        String why = reason(reason);
        if (endDate == null) {
            throw DomainProblem.invalid("end_date_out_of_range");
        }
        catalog.lockProject(initial.project());
        users.lock(initial.user());
        var member = members.find(id).orElseThrow(DomainProblem::notFound);
        if (member.role() != Role.DEVELOPER || member.status() != MembershipStatus.ACTIVE) {
            throw DomainProblem.conflict("membership_not_active");
        }
        // The cap counts from the day of the extension (REQ-9, DD-36).
        Instant end = AccessDates.extensionEnd(member.endsAt(), null, endDate, AccessDates.today(clock),
                settings.access().maxDuration());
        UUID grant = grants.assign(member.user(), member.project(), caller.userId(), end, true);
        grants.link(grant, member.id());
        grants.reason(grant, why);
        members.renew(member.id(), grant, end);
        var project = catalog.project(member.project());
        audit.append(new AuditLog.Event(caller.userId(), member.user(), "MEMBERSHIP_EXTENDED", project.organizationId(),
                project.id(), member.id().toString(), member.endsAt().toString(), end.toString(), why));
        notifications.decided(member.user(), project, "Your access to " + project.name() + " was extended",
                "Your access to " + project.name() + " now lasts until " + Notifications.day(end) + ".", "/access");
    }

    @Override
    @Transactional
    public int lapseGrants() {
        Instant now = clock.instant();
        int lapsed = 0;
        for (var grant : grants.allWaiting()) {
            if (now.isBefore(expiry(grant))) {
                continue;
            }
            grants.close(grant.id(), RequestStatus.CANCELLED);
            var project = catalog.project(grant.project());
            audit.append(new AuditLog.Event(null, grant.user(), "DIRECT_GRANT_LAPSED", project.organizationId(),
                    project.id(), grant.id().toString(), null, null, null));
            if (grant.decidedBy() != null) {
                notifications.grantLapsed(grant.decidedBy(), project, users.get(grant.user()));
            }
            lapsed++;
        }
        return lapsed;
    }

    /** The acceptance timeout from the grant, or its end date, whichever comes first (DD-43). */
    private Instant expiry(GrantStore.Grant grant) {
        Instant timeout = grant.requestedAt().atZone(AccessDates.BERLIN).plus(settings.access().acceptanceTimeout())
                .toInstant();
        return grant.endsAt() != null && grant.endsAt().isBefore(timeout) ? grant.endsAt() : timeout;
    }

    private DirectGrant view(GrantStore.Grant grant) {
        var account = users.get(grant.user());
        var project = catalog.project(grant.project());
        String period = grant.duration() != null ? grant.duration().toTotalMonths() + " months from joining the team"
                : "until " + Notifications.day(grant.endsAt());
        return new DirectGrant(grant.id(), project.id(), project.name(), account.id(), account.name(), account.tumId(),
                account.github() == null ? null : account.github().login(), period, grant.reason(), grant.requestedAt(),
                expiry(grant));
    }
}
