package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;

import org.springframework.stereotype.Service;

import de.tum.cit.aet.lanyard.platform.AuditLog;

@Service
class DatabaseAuditLog implements AuditLog {

    private final AuditEventRepository events;

    private final Clock clock;

    DatabaseAuditLog(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Override
    public void append(Event event) {
        events.save(new AuditEvent(clock.instant(), event));
    }
}
