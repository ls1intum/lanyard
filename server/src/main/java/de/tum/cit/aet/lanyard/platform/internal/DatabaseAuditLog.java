package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.SqlTime;

@Service
class DatabaseAuditLog implements AuditLog {

    private final JdbcClient sql;

    private final Clock clock;

    DatabaseAuditLog(JdbcClient sql, Clock clock) {
        this.sql = sql;
        this.clock = clock;
    }

    @Override
    public void append(Event event) {
        sql.sql("""
                INSERT INTO audit_event (occurred_at, actor_type, actor_id, affected_user_id, action,
                    organization_id, project_id, subject, old_value, new_value, details)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .params(SqlTime.utc(clock.instant()), event.actor() == null ? "SYSTEM" : "USER", event.actor(),
                        event.affectedUser(), event.action(), event.organization(), event.project(), event.subject(),
                        event.oldValue(), event.newValue(), event.details())
                .update();
    }
}
