package de.tum.cit.aet.lanyard.access.internal;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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

    AccessService(MembershipStore members, GrantStore grants, UserDirectory users, OrganizationCatalog catalog,
            PermissionCheck permissions, MembershipLifecycle lifecycle, ProvisioningCommands provisioning,
            ConductService conduct, Settings settings, Clock clock, AuditLog audit,
            @Value("${lanyard.github.web-url:https://github.com}") URI githubWeb) {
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
        permissions.requirePlatformAdmin(caller);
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
        var member = members.find(memberId).orElseThrow();
        lifecycle.queueAddition(member);
        append(caller, account.id(), "MAINTAINER_APPOINTED", project, memberId, null, day.toString(), null);
        return maintainer(member);
    }

    @Override
    @Transactional
    public Maintainer renew(UUID project, UUID user, LocalDate day, Caller caller) {
        permissions.requirePlatformAdmin(caller);
        if (caller.userId().equals(user)) {
            throw new DomainProblem(403, "own_appointment");
        }
        Instant end = appointmentEnd(day);
        catalog.lockProject(project);
        users.lock(user);
        var member = openMaintainer(project, user);
        UUID grant = grants.assign(user, project, caller.userId(), end, true);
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
        permissions.requirePlatformAdmin(caller);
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
    public OpenState openState(UUID id, boolean showReasons) {
        var project = catalog.project(id);
        var reasons = new ArrayList<NotOpenBecause>();
        if (!project.installationVerified()) {
            reasons.add(NotOpenBecause.INSTALLATION_NOT_VERIFIED);
        }
        if (project.setupState() != OrganizationCatalog.SetupState.READY) {
            reasons.add(NotOpenBecause.BEING_SET_UP);
        }
        if (activeMaintainers(id).isEmpty()) {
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
        return new AccessPeriods(List.of(), settings.access().maxDuration().toString());
    }

    @Override
    @Transactional
    public OwnRequest request(UUID id, String digest, Caller caller) {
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
        ConductText text = conduct.current();
        if (!text.sha256().equals(digest)) {
            throw DomainProblem.conflict("conduct_changed");
        }
        UUID grant = grants.request(user.id(), id, settings.access().maxDuration(), text);
        append(caller, user.id(), "REQUEST_SENT", project, grant, null, null, null);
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
    public ReviewItem approve(UUID id, boolean confirmed, Caller caller) {
        var grant = decision(id, caller);
        if (!confirmed) {
            throw DomainProblem.invalid("picture_not_confirmed");
        }
        var project = catalog.project(grant.project());
        if (!project.ready()) {
            throw DomainProblem.conflict("project_not_ready");
        }
        grants.decide(id, caller.userId(), RequestStatus.APPROVED, null);
        UUID member = members.create(grant.user(), project.organizationId(), project.id(), id, Role.DEVELOPER, null);
        lifecycle.queueAddition(members.find(member).orElseThrow());
        append(caller, grant.user(), "REQUEST_APPROVED", project, id, "PENDING", "APPROVED", null);
        return review(grants.get(id));
    }

    @Override
    @Transactional
    public ReviewItem reject(UUID id, String comment, Caller caller) {
        var grant = decision(id, caller);
        if (comment == null || comment.isBlank() || comment.strip().length() > 500) {
            throw DomainProblem.invalid("comment_required");
        }
        grants.decide(id, caller.userId(), RequestStatus.REJECTED, comment.strip());
        append(caller, grant.user(), "REQUEST_REJECTED", catalog.project(grant.project()), id, "PENDING", "REJECTED",
                comment.strip());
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
        return new OwnRequest(grant.id(), grant.project(), catalog.project(grant.project()).name(), grant.status(),
                grant.requestedAt(), grant.decidedAt(), grant.rejectionComment(), period(grant.duration()));
    }

    private ReviewItem review(GrantStore.Grant grant) {
        var user = users.get(grant.user());
        var github = user.github();
        var requester = new Requester(user.id(), user.name(), user.tumId(), github.id(), github.login(),
                github.avatarUrl(), githubWeb.resolve("/" + github.login()));
        return new ReviewItem(grant.id(), grant.status(), grant.requestedAt(), requester, period(grant.duration()),
                grants.acceptedAt(grant.id()), grant.rejectionComment());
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
