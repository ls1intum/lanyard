package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface LegacyExemptionRepository extends JpaRepository<LegacyExemption, UUID> {

    List<LegacyExemption> findByOrganizationIdOrderByEndsAtAscIdAsc(UUID organizationId);
}
