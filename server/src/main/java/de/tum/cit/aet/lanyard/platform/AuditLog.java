package de.tum.cit.aet.lanyard.platform;

import java.util.UUID;

/** Appends to the audit log. Lanyard never changes or deletes audit events (DD-41). */
public interface AuditLog {

    void append(Event event);

    record Event(UUID actor, UUID affectedUser, String action, UUID organization, UUID project, String subject,
            String oldValue, String newValue, String details) {
    }
}
