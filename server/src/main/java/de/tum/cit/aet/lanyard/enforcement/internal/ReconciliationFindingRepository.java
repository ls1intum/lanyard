package de.tum.cit.aet.lanyard.enforcement.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReconciliationFindingRepository extends JpaRepository<ReconciliationFinding, UUID> {

    List<ReconciliationFinding> findByRunId(UUID runId);

    List<ReconciliationFinding> findByTaskId(UUID taskId);
}
