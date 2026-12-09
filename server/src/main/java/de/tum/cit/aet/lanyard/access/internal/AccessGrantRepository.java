package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.tum.cit.aet.lanyard.access.internal.AccessGrant.Origin;
import de.tum.cit.aet.lanyard.access.internal.GrantStore.Grant;

/**
 * Reads return {@link Grant} projections, not entities: a read after a lock then sees the latest committed row rather
 * than an entity loaded earlier in the transaction.
 */
interface AccessGrantRepository extends JpaRepository<AccessGrant, UUID> {

    Optional<Grant> findGrantById(UUID id);

    Optional<Grant> findGrantByIdAndOrigin(UUID id, Origin origin);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccessGrant> findLockedByIdAndOrigin(UUID id, Origin origin);

    List<Grant> findByUserAndStatusInOrderByRequestedAtAscIdAsc(UUID user, Collection<RequestStatus> status);

    boolean existsByUserAndProjectAndAwaitsAcceptanceTrueAndStatus(UUID user, UUID project, RequestStatus status);

    List<Grant> findByUserAndAwaitsAcceptanceTrueAndStatusOrderByRequestedAtAscIdAsc(UUID user, RequestStatus status);

    List<Grant> findByProjectAndAwaitsAcceptanceTrueAndStatusOrderByRequestedAtAscIdAsc(UUID project,
            RequestStatus status);

    List<Grant> findByAwaitsAcceptanceTrueAndStatusOrderByRequestedAtAscIdAsc(RequestStatus status);

    Optional<Grant> findFirstByMembershipAndKindAndStatus(UUID membership, AccessGrant.Kind kind, RequestStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccessGrant> findLockedById(UUID id);

    boolean existsByMembershipAndKindAndStatus(UUID membership, AccessGrant.Kind kind, RequestStatus status);

    boolean existsByUserAndProjectAndStatus(UUID user, UUID project, RequestStatus status);

    List<Grant> findByUserAndOriginOrderByRequestedAtDescIdAsc(UUID user, Origin origin);

    List<Grant> findByProjectAndOriginOrderByRequestedAtAscIdAsc(UUID project, Origin origin);

    List<Grant> findByProjectAndOriginAndStatusOrderByRequestedAtAscIdAsc(UUID project, Origin origin,
            RequestStatus status);

    /** Pending requests and direct grants waiting for acceptance. */
    @Query("""
            SELECT count(g) FROM AccessGrant g WHERE g.project = :project
                AND (g.status = :pending OR g.status = :approved AND g.awaitsAcceptance = true)
            """)
    long countOpen(UUID project, RequestStatus pending, RequestStatus approved);

    // Grants and memberships refer to each other, so the links go first (PRJ-9, spec 017).

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "UPDATE access_grant SET membership_id = NULL WHERE project_id IN (:projects)")
    int unlinkMemberships(Collection<UUID> projects);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            DELETE FROM conduct_acceptance
            WHERE grant_id IN (SELECT id FROM access_grant WHERE project_id IN (:projects))
            """)
    int deleteAcceptances(Collection<UUID> projects);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM access_grant WHERE project_id IN (:projects)")
    int deleteByProjects(Collection<UUID> projects);

    List<Grant> findByUser(UUID user);

    // The same order for a deleted account (spec 019).

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "UPDATE access_grant SET membership_id = NULL WHERE user_id = :user")
    int unlinkMembershipsOfUser(UUID user);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            DELETE FROM conduct_acceptance WHERE grant_id IN (SELECT id FROM access_grant WHERE user_id = :user)
            """)
    int deleteAcceptancesOfUser(UUID user);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM access_grant WHERE user_id = :user")
    int deleteByUser(UUID user);
}
