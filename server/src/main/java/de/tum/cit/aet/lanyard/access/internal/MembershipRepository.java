package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.tum.cit.aet.lanyard.access.internal.MembershipStore.Member;
import de.tum.cit.aet.lanyard.access.internal.MembershipStore.ProjectMember;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

/**
 * Reads return {@link Member} projections, not entities: a read after a lock then sees the latest committed row rather
 * than an entity loaded earlier in the transaction.
 */
interface MembershipRepository extends JpaRepository<Membership, UUID>, JpaSpecificationExecutor<Membership> {

    Optional<Member> findMemberById(UUID id);

    List<Member> findByOrgAndStatusNot(UUID org, MembershipStatus status);

    List<Member> findByOrgAndStatus(UUID org, MembershipStatus status);

    List<Member> findByUserAndStatusNot(UUID user, MembershipStatus status);

    List<Member> findByStatusAndEndsAtGreaterThanAndEndsAtLessThanEqual(MembershipStatus status, Instant from,
            Instant to);

    List<Member> findByStatus(MembershipStatus status);

    boolean existsByUser(UUID user);

    Optional<Member> findByProjectAndUserAndRoleAndStatusNot(UUID project, UUID user, Role role,
            MembershipStatus status);

    List<Member> findByUserOrderByStartsAtDescIdAsc(UUID user);

    List<Member> findByProjectAndRoleAndStatusNotOrderByIdAsc(UUID project, Role role, MembershipStatus status);

    List<Member> findByProjectAndRoleAndStatusAndEndsAtAfterOrderByUserAscIdAsc(UUID project, Role role,
            MembershipStatus status, Instant after);

    List<ProjectMember> findByProjectAndStatusAndEndsAtAfter(UUID project, MembershipStatus status, Instant after);

    boolean existsByProjectAndUserAndRoleAndStatusAndEndsAtAfter(UUID project, UUID user, Role role,
            MembershipStatus status, Instant after);

    boolean existsByOrgAndUserAndStatusNot(UUID org, UUID user, MembershipStatus status);

    List<Member> findByStatusNotAndEndsAtLessThanEqualOrderByEndsAtAscIdAsc(MembershipStatus status, Instant at,
            Limit limit);

    /** A null project or user matches any. */
    @Query("""
            SELECT m FROM Membership m WHERE m.role = :role AND m.status = :status
                AND m.project = coalesce(:project, m.project) AND m.user = coalesce(:user, m.user)
            ORDER BY m.user, m.id
            """)
    List<Member> findWaiting(Role role, MembershipStatus status, UUID project, UUID user);

    @Query("SELECT count(DISTINCT m.user) FROM Membership m WHERE m.project = :project AND m.status <> :status")
    long countUsersByProjectAndStatusNot(UUID project, MembershipStatus status);

    @Query("SELECT count(DISTINCT m.user) FROM Membership m WHERE m.org = :org AND m.status <> :status")
    long countUsersByOrgAndStatusNot(UUID org, MembershipStatus status);

    List<Member> findByProjectAndStatusNotOrderByUserAscIdAsc(UUID project, MembershipStatus status);

    /** Deletes the memberships of deleted projects with their reminders (PRJ-9, spec 017). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM membership WHERE project_id IN (:projects)")
    int deleteByProjects(Collection<UUID> projects);

    /** Deletes the memberships of a deleted account with their reminders (spec 019). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM membership WHERE user_id = :user")
    int deleteByUser(UUID user);
}
