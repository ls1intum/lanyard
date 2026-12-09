package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

@Component
class MembershipStore {

    private final MembershipRepository memberships;

    MembershipStore(MembershipRepository memberships) {
        this.memberships = memberships;
    }

    record Member(UUID id, UUID user, UUID org, UUID project, Role role, MembershipStatus status, UUID grant,
            Instant startsAt, Instant endsAt, Instant endedAt, EndReason endReason) {
    }

    record ProjectMember(UUID user, Role role) {
    }

    UUID create(UUID user, UUID org, UUID project, UUID grant, Role role, Instant endsAt) {
        return memberships.save(new Membership(user, org, project, grant, role, endsAt)).id();
    }

    Optional<Member> open(UUID project, UUID user, Role role) {
        return memberships.findByProjectAndUserAndRoleAndStatusNot(project, user, role, MembershipStatus.ENDED);
    }

    Optional<Member> find(UUID id) {
        return memberships.findMemberById(id);
    }

    List<Member> endedInOrg(UUID org) {
        return memberships.findByOrgAndStatus(org, MembershipStatus.ENDED);
    }

    List<Member> openForUser(UUID user) {
        return memberships.findByUserAndStatusNot(user, MembershipStatus.ENDED);
    }

    /** Active memberships ending after {@code from} and at most at {@code to}. */
    List<Member> activeEndingBetween(Instant from, Instant to) {
        return memberships.findByStatusAndEndsAtGreaterThanAndEndsAtLessThanEqual(MembershipStatus.ACTIVE, from, to);
    }

    List<Member> provisioning() {
        return memberships.findByStatus(MembershipStatus.PROVISIONING);
    }

    boolean anyForUser(UUID user) {
        return memberships.existsByUser(user);
    }

    List<Member> openInOrg(UUID org) {
        return memberships.findByOrgAndStatusNot(org, MembershipStatus.ENDED);
    }

    List<Member> forUser(UUID user) {
        // PostgreSQL sorts nulls first in descending order.
        return memberships.findByUserOrderByStartsAtDescIdAsc(user);
    }

    List<Member> maintainers(UUID project) {
        return memberships.findByProjectAndRoleAndStatusNotOrderByIdAsc(project, Role.MAINTAINER,
                MembershipStatus.ENDED);
    }

    boolean activeMaintainer(UUID project, UUID user, Instant now) {
        return memberships.existsByProjectAndUserAndRoleAndStatusAndEndsAtAfter(project, user, Role.MAINTAINER,
                MembershipStatus.ACTIVE, now);
    }

    List<UUID> activeMaintainers(UUID project, Instant now) {
        return memberships.findByProjectAndRoleAndStatusAndEndsAtAfterOrderByUserAscIdAsc(project, Role.MAINTAINER,
                MembershipStatus.ACTIVE, now).stream().map(Member::user).toList();
    }

    List<ProjectMember> activeProjectMembers(UUID project, Instant now) {
        return memberships.findByProjectAndStatusAndEndsAtAfter(project, MembershipStatus.ACTIVE, now);
    }

    List<Member> waiting(UUID project, UUID user) {
        return memberships.findWaiting(Role.MAINTAINER, MembershipStatus.PROVISIONING, project, user);
    }

    boolean remaining(UUID org, UUID user) {
        return memberships.existsByOrgAndUserAndStatusNot(org, user, MembershipStatus.ENDED);
    }

    int count(UUID project) {
        return Math.toIntExact(memberships.countUsersByProjectAndStatusNot(project, MembershipStatus.ENDED));
    }

    int countInOrg(UUID org) {
        return Math.toIntExact(memberships.countUsersByOrgAndStatusNot(org, MembershipStatus.ENDED));
    }

    List<Member> openInProject(UUID project) {
        return memberships.findByProjectAndStatusNotOrderByUserAscIdAsc(project, MembershipStatus.ENDED);
    }

    void deleteUser(UUID user) {
        memberships.deleteByUser(user);
    }

    void deleteProjects(Collection<UUID> projects) {
        memberships.deleteByProjects(projects);
    }

    // The callers run in a transaction, which writes the changes on flush.

    void renew(UUID id, UUID grant, Instant end) {
        memberships.findById(id).ifPresent(membership -> membership.renew(grant, end));
    }

    void activate(UUID id, Instant started, Instant ends) {
        memberships.findById(id).ifPresent(membership -> membership.activate(started, ends));
    }

    void end(UUID id, Instant at, EndReason reason) {
        memberships.findById(id).ifPresent(membership -> membership.end(at, reason));
    }

    List<UUID> due(Instant now, int limit) {
        return memberships.findByStatusNotAndEndsAtLessThanEqualOrderByEndsAtAscIdAsc(MembershipStatus.ENDED, now,
                Limit.of(limit)).stream().map(Member::id).toList();
    }
}
