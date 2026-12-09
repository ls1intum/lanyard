package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.transaction.annotation.Transactional;

interface ProvisioningTaskRepository extends JpaRepository<ProvisioningTask, UUID> {

    /** With a pessimistic lock, a lock timeout of -2 makes Hibernate add {@code SKIP LOCKED}. */
    String SKIP_LOCKED = "-2";

    String LOCK_TIMEOUT = "jakarta.persistence.lock.timeout";

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProvisioningTask> findFirstByDedupeKeyOrderByPositionDesc(String dedupeKey);

    // Native: the conflict target is the partial unique index provisioning_open_key, which JPQL cannot express.
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO provisioning_task (id, type, dedupe_key, lane, membership_id, project_id, payload, status, next_attempt_at)
            VALUES (:id, :type, :dedupeKey, :lane, :membershipId, :projectId, CAST(:payload AS jsonb), 'PENDING', :now)
            ON CONFLICT (dedupe_key) WHERE status IN ('PENDING','FAILED') DO UPDATE SET
                status = 'PENDING', attempts = CASE WHEN provisioning_task.status = 'FAILED' THEN 0 ELSE provisioning_task.attempts END,
                next_attempt_at = CASE WHEN provisioning_task.status = 'FAILED' THEN excluded.next_attempt_at ELSE provisioning_task.next_attempt_at END,
                failure_kind = NULL, last_error = CASE WHEN provisioning_task.status = 'FAILED' THEN NULL ELSE provisioning_task.last_error END,
                outcome_at = NULL, outcome_applied_at = NULL
            """)
    void queueOpen(UUID id, String type, String dedupeKey, String lane, UUID membershipId, UUID projectId,
            String payload, Instant now);

    @Query("SELECT t.id FROM ProvisioningTask t WHERE t.dedupeKey = :dedupeKey AND t.status = PENDING")
    UUID findPendingId(String dedupeKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ProvisioningTask> findByDedupeKeyAndStatusIn(String dedupeKey, Collection<Status> statuses);

    /** Pending tasks that are due and first in their lane, in queue order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = LOCK_TIMEOUT, value = SKIP_LOCKED))
    @Query("""
            SELECT t FROM ProvisioningTask t
            WHERE t.status = PENDING AND t.nextAttemptAt <= :now
              AND NOT EXISTS (SELECT 1 FROM ProvisioningTask earlier
                  WHERE earlier.lane = t.lane AND earlier.position < t.position AND earlier.status = PENDING)
            ORDER BY t.position
            """)
    List<ProvisioningTask> findDue(Instant now, Limit limit);

    List<ProvisioningTask> findByStatusAndOutcomeOrderByPosition(Status status, Outcome outcome);

    // Native: PostgreSQL advisory locks have no JPQL equivalent.
    @Query(nativeQuery = true, value = "SELECT pg_try_advisory_xact_lock(hashtextextended(:lane, 0))")
    boolean tryLockLane(String lane);

    boolean existsByMembershipIdAndType(UUID membershipId, Type type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = LOCK_TIMEOUT, value = SKIP_LOCKED))
    Optional<ProvisioningTask> findByIdAndStatusAndOutcome(UUID id, Status status, Outcome outcome);

    @Transactional
    @Modifying
    @Query("""
            UPDATE ProvisioningTask t SET t.outcome = CANCELLED, t.outcomeDetails = NULL, t.outcomeAppliedAt = :now
            WHERE t.membershipId = :membershipId AND t.outcome = INVITED
            """)
    int cancelInvitations(UUID membershipId, Instant now);

    List<ProvisioningTask> findByMembershipIdOrderByPosition(UUID membershipId);

    boolean existsByMembershipIdInAndStatusIn(Collection<UUID> membershipIds, Collection<Status> statuses);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM provisioning_task WHERE membership_id IN (:membershipIds)")
    int deleteByMembershipIds(Collection<UUID> membershipIds);

    List<ProvisioningTask> findByDedupeKeyStartingWithAndStatusIn(String prefix, Collection<Status> statuses);

    // Native: reads the org from the JSON payload.
    @Query(nativeQuery = true, value = """
            SELECT CAST(payload AS text) FROM provisioning_task
            WHERE status IN ('PENDING','FAILED') AND CAST(payload -> 'org' ->> 'id' AS bigint) = :org
            """)
    List<String> findOpenPayloads(long org);

    // Native: reads the org from the JSON payload.
    @Query(nativeQuery = true, value = """
            SELECT id FROM provisioning_task
            WHERE status IN ('PENDING','FAILED') AND CAST(payload -> 'org' ->> 'id' AS bigint) = :org
            ORDER BY position
            """)
    List<UUID> findOpenIds(long org);

    /** Stops watching the invitations sent in the org (spec 017); like {@link #cancelInvitations}. */
    @Modifying(flushAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE provisioning_task SET outcome = 'CANCELLED', outcome_details = NULL, outcome_applied_at = :now
            WHERE status = 'DONE' AND outcome = 'INVITED' AND CAST(payload -> 'org' ->> 'id' AS bigint) = :org
            """)
    int cancelWatchedInvitations(long org, Instant now);

    List<ProvisioningTask> findByMembershipIdInAndTypeOrderByPosition(Collection<UUID> membershipIds, Type type);

    @Query("""
            SELECT t FROM ProvisioningTask t WHERE t.outcomeAt IS NOT NULL AND t.outcomeAppliedAt IS NULL
            ORDER BY t.outcomeAt, t.position
            """)
    List<ProvisioningTask> findUnapplied(Limit limit);

    Optional<ProvisioningTask> findByIdAndOutcomeAtIsNotNullAndOutcomeAppliedAtIsNull(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ProvisioningTask t WHERE t.id = :id AND t.outcomeAt IS NOT NULL AND t.outcomeAppliedAt IS NULL")
    Optional<ProvisioningTask> lockUnapplied(UUID id);

    /** Requeues failed tasks not requeued since {@code today} began, except those whose GitHub user is gone. */
    @Transactional
    @Modifying
    @Query("""
            UPDATE ProvisioningTask t SET t.status = PENDING, t.attempts = 0, t.nextAttemptAt = :now,
                t.lastRequeuedAt = :now, t.failureKind = NULL, t.outcomeAt = NULL, t.outcomeAppliedAt = NULL
            WHERE t.status = FAILED AND t.failureKind <> USER_GONE
                AND (t.lastRequeuedAt IS NULL OR t.lastRequeuedAt < :today)
            """)
    int requeueFailed(Instant now, Instant today);

    @Query("""
            SELECT t FROM ProvisioningTask t WHERE t.status = FAILED AND t.lastReportedAt IS NULL
            ORDER BY t.outcomeAt, t.position
            """)
    List<ProvisioningTask> findUnreported(Limit limit);

    @Transactional
    @Modifying
    @Query("""
            UPDATE ProvisioningTask t SET t.lastReportedAt = :now
            WHERE t.id = :id AND t.status = FAILED AND t.outcomeAt = :failureAt
            """)
    int markReported(UUID id, Instant failureAt, Instant now);

    /**
     * Tasks for the GitHub change log; a pending task with an error is retrying or waiting, without one it is queued.
     */
    @Query("""
            SELECT t FROM ProvisioningTask t
            WHERE (:failed = true AND t.status = FAILED)
               OR (:retrying = true AND t.status = PENDING AND t.lastError IS NOT NULL)
               OR (:queued = true AND t.status = PENDING AND t.lastError IS NULL)
               OR (:done = true AND t.status = DONE)
            ORDER BY t.position DESC
            """)
    Page<ProvisioningTask> findRuns(boolean failed, boolean retrying, boolean queued, boolean done, Pageable page);

    long countByStatus(Status status);

    long countByStatusAndLastErrorIsNotNull(Status status);
}
