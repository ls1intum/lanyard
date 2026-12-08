package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionSubject;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface LegacyExemptionRepository extends JpaRepository<LegacyExemption, UUID> {

    List<LegacyExemption> findByOrganizationIdOrderByEndsAtAscIdAsc(UUID organizationId);

    Optional<LegacyExemption> findByOrganizationIdAndSubjectTypeAndGithubIdAndEndedAtIsNull(UUID organizationId,
            ExemptionSubject subjectType, long githubId);
}
