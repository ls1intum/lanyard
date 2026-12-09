package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionSubject;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface LegacyExemptionRepository extends JpaRepository<LegacyExemption, UUID> {

    List<LegacyExemption> findByOrganizationIdOrderByEndsAtAscIdAsc(UUID organizationId);

    Optional<LegacyExemption> findByOrganizationIdAndSubjectTypeAndGithubIdAndEndedAtIsNull(UUID organizationId,
            ExemptionSubject subjectType, long githubId);

    /** Deletes in bulk (PRJ-9, spec 017); the transaction writes pending changes first. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM LegacyExemption l WHERE l.organizationId = :id")
    int deleteByOrganization(UUID id);

    /** Deletes the exemptions that ended, or whose last day passed, before {@code before} (spec 019 FR-005). */
    @Transactional
    @Modifying
    @Query("DELETE FROM LegacyExemption l WHERE COALESCE(l.endedAt, l.endsAt) < :before")
    int deleteOverBefore(Instant before);
}
