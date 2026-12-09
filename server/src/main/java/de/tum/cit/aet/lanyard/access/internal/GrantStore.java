package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ConductText;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.access.internal.AccessGrant.Kind;
import de.tum.cit.aet.lanyard.access.internal.AccessGrant.Origin;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Component
class GrantStore {

    private final AccessGrantRepository grants;

    private final ConductAcceptanceRepository acceptances;

    private final Clock clock;

    GrantStore(AccessGrantRepository grants, ConductAcceptanceRepository acceptances, Clock clock) {
        this.grants = grants;
        this.acceptances = acceptances;
        this.clock = clock;
    }

    record Grant(UUID id, UUID user, UUID project, Kind kind, Origin origin, RequestStatus status, Instant requestedAt,
            Instant decidedAt, UUID decidedBy, String rejectionComment, Period duration, Instant endsAt,
            UUID membership, String justification, String reason, boolean awaitsAcceptance) {
    }

    UUID assign(UUID user, UUID project, UUID actor, Instant end, boolean renewal) {
        return grants.save(AccessGrant.assigned(user, project, actor, clock.instant(), end, renewal)).id();
    }

    UUID request(UUID user, UUID project, Period duration, Instant endsAt, String justification, ConductText text) {
        Instant now = clock.instant();
        return accepted(AccessGrant.requested(user, project, now, duration, endsAt, justification), now, text);
    }

    UUID extension(UUID user, UUID project, UUID membership, Instant endsAt, String justification, ConductText text) {
        Instant now = clock.instant();
        return accepted(AccessGrant.extension(user, project, now, membership, endsAt, justification), now, text);
    }

    UUID direct(UUID user, UUID project, UUID actor, Period duration, Instant endsAt, String reason) {
        return grants.save(AccessGrant.direct(user, project, actor, clock.instant(), duration, endsAt, reason)).id();
    }

    /** Stores the acceptance of a direct grant and links its new membership (spec 014 US2). */
    void acceptDirect(UUID id, UUID membership, ConductText text) {
        var grant = grants.findById(id).orElseThrow(DomainProblem::notFound);
        acceptances.save(new ConductAcceptance(grant, clock.instant(), text.sourceUrl().toString(), text.sha256()));
        grant.accepted(membership);
    }

    void close(UUID id, RequestStatus status) {
        grants.findById(id).ifPresent(grant -> grant.close(status, clock.instant()));
    }

    void reason(UUID id, String reason) {
        grants.findById(id).ifPresent(grant -> grant.reason(reason));
    }

    /** Pending requests and extension requests, and direct grants waiting for acceptance, of a person. */
    List<Grant> open(UUID user) {
        return grants
                .findByUserAndStatusInOrderByRequestedAtAscIdAsc(user,
                        List.of(RequestStatus.PENDING, RequestStatus.APPROVED))
                .stream().filter(grant -> grant.status() == RequestStatus.PENDING || grant.awaitsAcceptance()).toList();
    }

    boolean waiting(UUID user, UUID project) {
        return grants.existsByUserAndProjectAndAwaitsAcceptanceTrueAndStatus(user, project, RequestStatus.APPROVED);
    }

    List<Grant> waitingFor(UUID user) {
        return grants.findByUserAndAwaitsAcceptanceTrueAndStatusOrderByRequestedAtAscIdAsc(user,
                RequestStatus.APPROVED);
    }

    List<Grant> waitingIn(UUID project) {
        return grants.findByProjectAndAwaitsAcceptanceTrueAndStatusOrderByRequestedAtAscIdAsc(project,
                RequestStatus.APPROVED);
    }

    List<Grant> allWaiting() {
        return grants.findByAwaitsAcceptanceTrueAndStatusOrderByRequestedAtAscIdAsc(RequestStatus.APPROVED);
    }

    /** The pending extension request of a membership, if any. */
    Optional<Grant> pendingExtension(UUID membership) {
        return grants.findFirstByMembershipAndKindAndStatus(membership, Kind.RENEW, RequestStatus.PENDING);
    }

    void lock(UUID id) {
        grants.findLockedById(id).orElseThrow(DomainProblem::notFound);
    }

    private UUID accepted(AccessGrant grant, Instant now, ConductText text) {
        var saved = grants.save(grant);
        acceptances.save(new ConductAcceptance(saved, now, text.sourceUrl().toString(), text.sha256()));
        return saved.id();
    }

    /** The callers run in a transaction, which writes the change on flush. */
    void link(UUID id, UUID membership) {
        grants.findById(id).ifPresent(grant -> grant.link(membership));
    }

    void fixEnd(UUID id, Instant end) {
        grants.findById(id).ifPresent(grant -> grant.fixEnd(end));
    }

    /** Whether an extension of this membership is pending. */
    boolean extensionPending(UUID membership) {
        return grants.existsByMembershipAndKindAndStatus(membership, Kind.RENEW, RequestStatus.PENDING);
    }

    int openCount(UUID project) {
        return Math.toIntExact(grants.countOpen(project, RequestStatus.PENDING, RequestStatus.APPROVED));
    }

    /** Drops the links to memberships and the acceptances, so that the memberships can be deleted next. */
    void unlinkProjects(Collection<UUID> projects) {
        grants.unlinkMemberships(projects);
        grants.deleteAcceptances(projects);
    }

    List<Grant> ofUser(UUID user) {
        return grants.findByUser(user);
    }

    /** Unlinks the memberships and deletes the conduct acceptances; the grants go after the memberships. */
    void unlinkUser(UUID user) {
        grants.unlinkMembershipsOfUser(user);
        grants.deleteAcceptancesOfUser(user);
    }

    void deleteUser(UUID user) {
        grants.deleteByUser(user);
    }

    void deleteProjects(Collection<UUID> projects) {
        grants.deleteByProjects(projects);
    }

    boolean pending(UUID user, UUID project) {
        return grants.existsByUserAndProjectAndStatus(user, project, RequestStatus.PENDING);
    }

    Grant get(UUID id) {
        return grants.findGrantById(id).orElseThrow(DomainProblem::notFound);
    }

    Grant request(UUID id, boolean lock) {
        if (lock) {
            grants.findLockedByIdAndOrigin(id, Origin.REQUESTED).orElseThrow(DomainProblem::notFound);
        }
        return grants.findGrantByIdAndOrigin(id, Origin.REQUESTED).orElseThrow(DomainProblem::notFound);
    }

    List<Grant> own(UUID user) {
        return grants.findByUserAndOriginOrderByRequestedAtDescIdAsc(user, Origin.REQUESTED);
    }

    List<Grant> review(UUID project, RequestStatus status) {
        var requests = status == null
                ? grants.findByProjectAndOriginOrderByRequestedAtAscIdAsc(project, Origin.REQUESTED)
                : grants.findByProjectAndOriginAndStatusOrderByRequestedAtAscIdAsc(project, Origin.REQUESTED, status);
        // Pending requests first; the sort is stable and keeps the order within each group.
        return requests.stream().sorted(Comparator.comparing(grant -> grant.status() != RequestStatus.PENDING))
                .toList();
    }

    Instant acceptedAt(UUID id) {
        return acceptances.findById(id).orElseThrow().acceptedAt();
    }

    /** The callers run in a transaction, which writes the decision on flush. */
    void decide(UUID id, UUID actor, RequestStatus status, String comment) {
        grants.findById(id).ifPresent(grant -> grant.decide(status, clock.instant(), actor, comment));
    }
}
