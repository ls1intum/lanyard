package de.tum.cit.aet.lanyard.platform;

import java.util.UUID;

public interface AuditLog {
    void append(Event event);

    record Event(UUID actor, UUID affectedUser, String action, UUID organization, UUID project,
                 String subject, String oldValue, String newValue, String details) {}
}
