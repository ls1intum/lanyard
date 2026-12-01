package de.tum.cit.aet.lanyard.platform.internal;

import org.springframework.data.repository.Repository;

/** Only appends: the audit log has no update or delete (DD-41). */
interface AuditEventRepository extends Repository<AuditEvent, Long> {

    AuditEvent save(AuditEvent event);
}
