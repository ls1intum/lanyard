package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Appends and reads; changes and deletes only to erase a deleted account or anonymize old events (DD-41, spec 019). */
interface AuditEventRepository extends Repository<AuditEvent, Long> {

    AuditEvent save(AuditEvent event);

    Page<AuditEvent> findAll(Specification<AuditEvent> specification, Pageable pageable);

    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM audit_event WHERE affected_user_id = :user")
    int deleteAbout(UUID user);

    @Modifying
    @Query(nativeQuery = true, value = "UPDATE audit_event SET actor_id = NULL WHERE actor_id = :user")
    int forgetActor(UUID user);

    /**
     * Removes the GitHub person from events without an affected Lanyard user that occurred before {@code before}: the
     * subject {@code USER:<id>:<login or name>} of the organization review, the cleanup list and exemptions, and the
     * login of org admin events. Exemption and org admin events also lose their details (the reason or the GitHub ID).
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE audit_event SET subject = :anonymous,
                details = CASE WHEN action LIKE 'EXEMPTION%' OR action IN ('ORG_ADMIN_ADDED', 'ORG_ADMIN_REMOVED')
                    THEN NULL ELSE details END
            WHERE affected_user_id IS NULL AND occurred_at < :before AND (subject LIKE 'USER:%'
                OR action IN ('ORG_ADMIN_ADDED', 'ORG_ADMIN_REMOVED') AND subject <> :anonymous)
            """)
    int anonymizeGitHubPeople(Instant before, String anonymous);
}
