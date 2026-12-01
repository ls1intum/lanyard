package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ConductText;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.Period;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.SqlTime;

@Component
class GrantStore {

    private final JdbcClient sql;

    private final Clock clock;

    GrantStore(JdbcClient sql, Clock clock) {
        this.sql = sql;
        this.clock = clock;
    }

    record Grant(UUID id, UUID user, UUID project, RequestStatus status, Instant requestedAt, Instant decidedAt,
            String rejectionComment, Period duration) {
    }

    UUID assign(UUID user, UUID project, UUID actor, Instant end, boolean renewal) {
        UUID id = UUID.randomUUID();
        var now = SqlTime.utc(clock.instant());
        sql.sql("""
                INSERT INTO access_grant (id,user_id,project_id,origin,kind,status,requested_at,decided_at,decided_by,ends_at)
                VALUES (?,?,?,'ASSIGNED',?,'APPROVED',?,?,?,?)
                """)
                .params(id, user, project, renewal ? "RENEW" : "NEW", now, now, actor, SqlTime.utc(end)).update();
        return id;
    }

    UUID request(UUID user, UUID project, Period duration, ConductText text) {
        UUID id = UUID.randomUUID();
        var now = SqlTime.utc(clock.instant());
        sql.sql("""
                INSERT INTO access_grant (id,user_id,project_id,origin,kind,status,requested_at,duration)
                VALUES (?,?,?,'REQUESTED','NEW','PENDING',?,?)
                """).params(id, user, project, now, duration.toString()).update();
        sql.sql("INSERT INTO conduct_acceptance(grant_id, accepted_at, source_url, sha256) VALUES (?,?,?,?)")
                .params(id, now, text.sourceUrl().toString(), text.sha256()).update();
        return id;
    }

    boolean pending(UUID user, UUID project) {
        return sql.sql("""
                SELECT EXISTS (SELECT 1 FROM access_grant WHERE user_id = ? AND project_id = ? AND status = 'PENDING')
                """).params(user, project).query(Boolean.class).single();
    }

    Grant get(UUID id) {
        return sql.sql("SELECT * FROM access_grant WHERE id = ?").param(id).query(GrantStore::map).optional()
                .orElseThrow(DomainProblem::notFound);
    }

    Grant request(UUID id, boolean lock) {
        return sql.sql("SELECT * FROM access_grant WHERE id = ? AND origin = 'REQUESTED'" + (lock ? " FOR UPDATE" : ""))
                .param(id).query(GrantStore::map).optional().orElseThrow(DomainProblem::notFound);
    }

    List<Grant> own(UUID user) {
        return sql.sql(
                "SELECT * FROM access_grant WHERE user_id = ? AND origin = 'REQUESTED' ORDER BY requested_at DESC, id")
                .param(user).query(GrantStore::map).list();
    }

    List<Grant> review(UUID project, RequestStatus status) {
        String filter = status == null ? null : status.name();
        return sql.sql("""
                SELECT * FROM access_grant WHERE project_id = ? AND origin = 'REQUESTED'
                    AND (?::text IS NULL OR status = ?)
                ORDER BY (status = 'PENDING') DESC, requested_at, id
                """).params(project, filter, filter).query(GrantStore::map).list();
    }

    Instant acceptedAt(UUID id) {
        return sql.sql("SELECT accepted_at FROM conduct_acceptance WHERE grant_id = ?").param(id)
                .query(OffsetDateTime.class).single().toInstant();
    }

    void decide(UUID id, UUID actor, RequestStatus status, String comment) {
        sql.sql("UPDATE access_grant SET status = ?, decided_at = ?, decided_by = ?, rejection_comment = ? WHERE id = ?")
                .params(status.name(), SqlTime.utc(clock.instant()), actor, comment, id).update();
    }

    private static Grant map(ResultSet row, int index) throws SQLException {
        String duration = row.getString("duration");
        return new Grant(row.getObject("id", UUID.class), row.getObject("user_id", UUID.class),
                row.getObject("project_id", UUID.class), RequestStatus.valueOf(row.getString("status")),
                SqlTime.instant(row, "requested_at"), SqlTime.instant(row, "decided_at"),
                row.getString("rejection_comment"), duration == null ? null : Period.parse(duration));
    }
}
