package de.tum.cit.aet.lanyard.platform;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Appends to the audit log. Lanyard never changes or deletes audit events (DD-41), except when it deletes an inactive
 * account (spec 019).
 */
public interface AuditLog {

    void append(Event event);

    /** A page of events within the scope, newest first unless {@code oldestFirst} (spec 015, DD-41). */
    Page search(Query query);

    /**
     * Erases a deleted account from the log (spec 019 FR-004): deletes the events about the person and removes them as
     * the actor of events about others. Returns how many events were deleted.
     */
    int erase(UUID user);

    /**
     * The scope is everything, or the events of the given orgs and projects; the filters combine with AND.
     * {@code text} matches action, subject, old and new value and details, ignoring case.
     */
    record Query(boolean all, Set<UUID> organizations, Set<UUID> projects, String text, UUID actor, UUID affectedUser,
            UUID organization, UUID project, String action, Instant from, Instant to, boolean oldestFirst, int page,
            int size) {
    }

    record Entry(long id, Instant occurredAt, String actorType, UUID actor, UUID affectedUser, String action,
            UUID organization, UUID project, String subject, String oldValue, String newValue, String details) {
    }

    record Page(List<Entry> items, long total) {
    }

    record Event(UUID actor, UUID affectedUser, String action, UUID organization, UUID project, String subject,
            String oldValue, String newValue, String details) {
    }
}
