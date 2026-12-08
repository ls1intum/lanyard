package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.identity.IdentityEvents;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationEvents;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;

@Service
class MembershipLifecycle {

    private final MembershipStore members;

    private final GrantStore grants;

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final ProvisioningCommands provisioning;

    private final AuditLog audit;

    private final Clock clock;

    private final Notifications notifications;

    MembershipLifecycle(MembershipStore members, GrantStore grants, UserDirectory users, OrganizationCatalog catalog,
            ProvisioningCommands provisioning, AuditLog audit, Clock clock, Notifications notifications) {
        this.notifications = notifications;
        this.members = members;
        this.grants = grants;
        this.users = users;
        this.catalog = catalog;
        this.provisioning = provisioning;
        this.audit = audit;
        this.clock = clock;
    }

    void queueAddition(MembershipStore.Member member) {
        var account = users.get(member.user());
        if (account.github() == null) {
            return;
        }
        User user = githubUser(account);
        provisioning.cancelPending(TaskRequests.exit(catalog.githubOrg(member.org()), user));
        if (member.endsAt() != null && !clock.instant().isBefore(member.endsAt())) {
            return;
        }
        catalog.target(member.project(), member.role()).ifPresent(target -> {
            members.forUser(member.user()).stream()
                    .filter(previous -> previous.status() == MembershipStatus.ENDED && previous.role() == member.role()
                            && previous.project().equals(member.project()))
                    .forEach(previous -> provisioning.cancelPending(TaskRequests.removal(previous.id())));
            provisioning.queue(TaskRequests.member(Type.ADD_MEMBER, member.project(), member.id(), target.org(),
                    target.team(), user, null));
        });
    }

    @EventListener
    public void linked(IdentityEvents.GitHubLinked event) {
        members.waiting(null, event.userId()).forEach(this::queueAddition);
    }

    @EventListener
    public void teamReady(OrganizationEvents.TeamReady event) {
        if (event.role() == OrganizationCatalog.Role.MAINTAINER) {
            for (var candidate : members.waiting(event.projectId(), null)) {
                users.lock(candidate.user());
                members.find(candidate.id()).filter(member -> member.status() == MembershipStatus.PROVISIONING)
                        .ifPresent(this::queueAddition);
            }
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void apply(Task candidate) {
        if (candidate.request().type() != Type.ADD_MEMBER || candidate.request().membershipId() == null) {
            return;
        }
        members.find(candidate.request().membershipId()).ifPresent(member -> users.lock(member.user()));
        provisioning.lockUnapplied(candidate.id()).ifPresent(task -> {
            members.find(task.request().membershipId())
                    .filter(member -> member.status() == MembershipStatus.PROVISIONING)
                    .ifPresent(member -> apply(member, task));
            provisioning.markApplied(task.id());
        });
    }

    private void apply(MembershipStore.Member member, Task task) {
        if (task.failure() == Failure.USER_GONE) {
            end(member, EndReason.PROVISIONING_FAILED, null);
            return;
        }
        if (task.result() == null) {
            return;
        }
        switch (task.result().outcome()) {
            case ADDED, JOINED -> activate(member, task.outcomeAt());
            case INVITATION_FAILED -> end(member, EndReason.INVITATION_EXPIRED, null);
            default -> {
            }
        }
    }

    private void activate(MembershipStore.Member member, Instant start) {
        if (member.endsAt() != null && !start.isBefore(member.endsAt())) {
            end(member, EndReason.EXPIRED, null);
            return;
        }
        Instant end = member.endsAt();
        if (end == null) {
            // The day of joining plus the preset, through the end of that day in Europe/Berlin (DD-6, spec 008 FR-004).
            end = AccessDates.endOf(AccessDates.day(start).plus(grants.get(member.grant()).duration()));
        }
        members.activate(member.id(), start, end);
        audit(member, null, "MEMBERSHIP_STARTED", null);
    }

    void end(MembershipStore.Member member, EndReason reason, UUID actor) {
        end(member, reason, actor, false);
    }

    /**
     * Ends a membership and queues its removals. The removal from the org follows the org's cleanup mode, unless
     * {@code forceOrgExit}, which offboarding sets (spec 011 FR-002, spec 012).
     */
    void end(MembershipStore.Member member, EndReason reason, UUID actor, boolean forceOrgExit) {
        end(member, reason, actor, forceOrgExit, true);
    }

    /** {@code projectContinues} is false while the project is deleted: nobody is told it lacks a maintainer then. */
    void end(MembershipStore.Member member, EndReason reason, UUID actor, boolean forceOrgExit,
            boolean projectContinues) {
        if (member.status() == MembershipStatus.ENDED) {
            return;
        }
        members.end(member.id(), clock.instant(), reason);
        boolean cancelled = reason != EndReason.PROVISIONING_FAILED
                && provisioning.cancelPending(TaskRequests.addition(member.id()));
        var account = users.get(member.user());
        if (account.github() != null && reason != EndReason.PROVISIONING_FAILED
                && reason != EndReason.INVITATION_EXPIRED) {
            User user = githubUser(account);
            Org org = catalog.githubOrg(member.org());
            Optional<Task> addition = provisioning.tasksOf(member.id()).stream()
                    .filter(task -> task.request().type() == Type.ADD_MEMBER).reduce((first, last) -> last);
            boolean remaining = members.remaining(member.org(), member.user());
            if (!cancelled && addition.isPresent() && addition.get().result() != null) {
                var result = addition.get().result();
                if (Set.of(Outcome.INVITED, Outcome.JOINED, Outcome.ADDED).contains(result.outcome())) {
                    // Another pending or active membership in the org may rely on the same org invitation
                    // (spec 004 FR-024): keep it then and only remove the team; the org exit cancels it at the end.
                    Long invitation = remaining ? null : result.invitationId();
                    catalog.target(member.project(), member.role())
                            .ifPresent(target -> provisioning.queue(TaskRequests.member(Type.REMOVE_MEMBER,
                                    member.project(), member.id(), target.org(), target.team(), user, invitation)));
                }
            }
            boolean cleanup = forceOrgExit
                    || catalog.cleanupMode(member.org()) == OrganizationCatalog.CleanupMode.AUTOMATIC;
            if (!remaining && cleanup && (addition.isPresent() || member.startsAt() != null)) {
                provisioning.queue(TaskRequests.removeOrg(member.project(), org, user));
            }
        }
        audit(member, actor, "MEMBERSHIP_ENDED", reason.name());
        if (projectContinues && member.role() == OrganizationCatalog.Role.MAINTAINER
                && members.activeMaintainers(member.project(), clock.instant()).isEmpty()) {
            notifications.noMaintainer(catalog.project(member.project()));
        }
    }

    @Transactional
    public void expire(UUID id) {
        members.find(id).ifPresent(candidate -> {
            users.lock(candidate.user());
            members.find(id).filter(member -> member.endsAt() != null && !member.endsAt().isAfter(clock.instant()))
                    .ifPresent(member -> end(member, EndReason.EXPIRED, null));
        });
    }

    static User githubUser(UserDirectory.Account account) {
        return new User(Long.parseLong(account.github().id()), account.github().login());
    }

    private void audit(MembershipStore.Member member, UUID actor, String action, String details) {
        audit.append(new AuditLog.Event(actor, member.user(), action, member.org(), member.project(),
                member.id().toString(), null, null, details));
    }
}
