package de.tum.cit.aet.lanyard.platform;

import java.util.UUID;

/** Appends to the audit log, which the runtime database role cannot change or delete. */
public interface AuditLog {

    void append(Event event);

    record Event(UUID actor, UUID affectedUser, String action, UUID organization, UUID project, String subject,
            String oldValue, String newValue, String details) {
    }
}
