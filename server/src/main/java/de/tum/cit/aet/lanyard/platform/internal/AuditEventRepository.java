package de.tum.cit.aet.lanyard.platform.internal;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Appends and reads; changes and deletes only to erase a deleted account (DD-41, spec 019). */
interface AuditEventRepository extends Repository<AuditEvent, Long> {

    AuditEvent save(AuditEvent event);

    Page<AuditEvent> findAll(Specification<AuditEvent> specification, Pageable pageable);

    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM audit_event WHERE affected_user_id = :user")
    int deleteAbout(UUID user);

    @Modifying
    @Query(nativeQuery = true, value = "UPDATE audit_event SET actor_id = NULL WHERE actor_id = :user")
    int forgetActor(UUID user);
}
