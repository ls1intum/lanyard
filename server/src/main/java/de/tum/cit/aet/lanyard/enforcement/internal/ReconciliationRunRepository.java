package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.enforcement.Enforcement.RunStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, UUID> {

    List<ReconciliationRun> findByOrganizationIdOrderByStartedAtDesc(UUID organizationId, Limit limit);

    Optional<ReconciliationRun> findFirstByOrganizationIdAndDryRunTrueAndStatusAndStartedAtAfterOrderByStartedAtDesc(
            UUID organizationId, RunStatus status, Instant after);

    List<ReconciliationRun> findByStatusAndStartedAtBefore(RunStatus status, Instant before);

    List<ReconciliationRun> findByStartedAtBefore(Instant before);

    Optional<ReconciliationRun> findFirstByOrganizationIdAndStatusOrderByStartedAtDesc(UUID organizationId,
            RunStatus status);

    Optional<ReconciliationRun> findFirstByOrganizationIdAndDryRunTrueAndStatusOrderByStartedAtDesc(UUID organizationId,
            RunStatus status);
}
