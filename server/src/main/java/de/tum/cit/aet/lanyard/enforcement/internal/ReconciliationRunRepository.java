package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.enforcement.Enforcement.RunStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, UUID> {

    /** Locks the run, so the stale-run sweep and the end of the run cannot both decide its status. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ReconciliationRun> findLockedById(UUID id);

    /** Deletes the org's runs; the database deletes their findings (spec 017). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ReconciliationRun r WHERE r.organizationId = :organization")
    int deleteByOrganization(UUID organization);

    List<ReconciliationRun> findByOrganizationIdOrderByStartedAtDesc(UUID organizationId, Limit limit);

    Optional<ReconciliationRun> findFirstByOrganizationIdAndDryRunTrueAndStatusAndStartedAtAfterOrderByStartedAtDesc(
            UUID organizationId, RunStatus status, Instant after);

    /** Locked: a run that completes meanwhile drops out of the result instead of being failed afterwards. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ReconciliationRun> findByStatusAndStartedAtBefore(RunStatus status, Instant before);

    List<ReconciliationRun> findByStartedAtBefore(Instant before);

    Optional<ReconciliationRun> findFirstByOrganizationIdAndStatusOrderByStartedAtDesc(UUID organizationId,
            RunStatus status);

    Optional<ReconciliationRun> findFirstByOrganizationIdAndDryRunTrueAndStatusOrderByStartedAtDesc(UUID organizationId,
            RunStatus status);
}
