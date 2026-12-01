package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Payload;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Result;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRequest;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.platform.SqlTime;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
class Tasks {

    private final JdbcClient sql;

    private final JsonMapper json;

    private final Clock clock;

    private final ApplicationEventPublisher events;

    Tasks(JdbcClient sql, JsonMapper json, Clock clock, ApplicationEventPublisher events) {
        this.sql = sql;
        this.json = json;
        this.clock = clock;
        this.events = events;
    }

    UUID queue(TaskRequest request) {
        if (request.type() == Type.ADD_MEMBER) {
            var previous = sql
                    .sql("""
                            SELECT id, status FROM provisioning_task WHERE dedupe_key = ? ORDER BY position DESC LIMIT 1 FOR UPDATE
                            """)
                    .param(request.dedupeKey())
                    .query((row, index) -> new Existing(row.getObject(1, UUID.class), Status.valueOf(row.getString(2))))
                    .optional();
            if (previous.isPresent() && previous.get().status() == Status.DONE) {
                return previous.get().id();
            }
        }
        return sql
                .sql("""
                        INSERT INTO provisioning_task (id, type, dedupe_key, lane, membership_id, project_id, payload, status, next_attempt_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, 'PENDING', ?)
                        ON CONFLICT (dedupe_key) WHERE status IN ('PENDING','FAILED') DO UPDATE SET
                            status = 'PENDING', attempts = CASE WHEN provisioning_task.status = 'FAILED' THEN 0 ELSE provisioning_task.attempts END,
                            next_attempt_at = CASE WHEN provisioning_task.status = 'FAILED' THEN excluded.next_attempt_at ELSE provisioning_task.next_attempt_at END,
                            failure_kind = NULL, last_error = CASE WHEN provisioning_task.status = 'FAILED' THEN NULL ELSE provisioning_task.last_error END,
                            outcome_at = NULL, outcome_applied_at = NULL
                        RETURNING id
                        """)
                .params(UUID.randomUUID(), request.type().name(), request.dedupeKey(), request.lane(),
                        request.membershipId(), request.projectId(), json.writeValueAsString(request.payload()),
                        SqlTime.utc(clock.instant()))
                .query(UUID.class).single();
    }

    record Existing(UUID id, Status status) {
    }

    boolean cancel(String key) {
        var ids = sql.sql("""
                UPDATE provisioning_task SET status = 'DONE', outcome = 'CANCELLED', outcome_details = NULL,
                    failure_kind = NULL, last_error = NULL, outcome_at = ?, outcome_applied_at = NULL
                WHERE dedupe_key = ? AND status IN ('PENDING','FAILED') RETURNING id
                """).params(SqlTime.utc(clock.instant()), key).query(UUID.class).list();
        ids.forEach(this::changed);
        return !ids.isEmpty();
    }

    Optional<Task> due() {
        return sql.sql("""
                SELECT t.* FROM provisioning_task t
                WHERE t.status = 'PENDING' AND t.next_attempt_at <= ?
                  AND NOT EXISTS (SELECT 1 FROM provisioning_task earlier
                      WHERE earlier.lane = t.lane AND earlier.position < t.position AND earlier.status = 'PENDING')
                ORDER BY t.position LIMIT 1 FOR UPDATE OF t SKIP LOCKED
                """).param(SqlTime.utc(clock.instant())).query(this::map).optional();
    }

    List<UUID> invitations(Long org) {
        return sql.sql("""
                SELECT id FROM provisioning_task WHERE status = 'DONE' AND outcome = 'INVITED'
                    AND (?::bigint IS NULL OR (payload->'org'->>'id')::bigint = ?::bigint)
                ORDER BY position
                """).params(org, org).query(UUID.class).list();
    }

    boolean lockLane(String lane) {
        return sql.sql("SELECT pg_try_advisory_xact_lock(hashtextextended(?, 0))").param(lane).query(Boolean.class)
                .single();
    }

    boolean removalIssued(UUID membership) {
        return sql.sql(
                "SELECT EXISTS(SELECT 1 FROM provisioning_task WHERE membership_id = ? AND type = 'REMOVE_MEMBER')")
                .param(membership).query(Boolean.class).single();
    }

    Optional<Task> lockInvitation(UUID id) {
        return sql.sql("""
                SELECT * FROM provisioning_task WHERE id = ? AND status = 'DONE' AND outcome = 'INVITED'
                FOR UPDATE SKIP LOCKED
                """).param(id).query(this::map).optional();
    }

    void stopWatching(UUID membershipId) {
        sql.sql("""
                UPDATE provisioning_task SET outcome = 'CANCELLED', outcome_details = NULL, outcome_applied_at = ?
                WHERE membership_id = ? AND outcome = 'INVITED'
                """).params(SqlTime.utc(clock.instant()), membershipId).update();
    }

    void finish(Task task, Result result) {
        sql.sql("""
                UPDATE provisioning_task SET status = 'DONE', outcome = ?, outcome_details = ?::jsonb, outcome_at = ?,
                    outcome_applied_at = NULL, last_error = NULL, failure_kind = NULL
                WHERE id = ?
                """).params(result.outcome().name(), json.writeValueAsString(result), SqlTime.utc(clock.instant()),
                task.id()).update();
        changed(task.id());
    }

    void defer(Task task, Instant next, int attempts, String message) {
        sql.sql("""
                UPDATE provisioning_task SET next_attempt_at = ?, attempts = ?, last_error = ? WHERE id = ?
                """).params(SqlTime.utc(next), attempts, message, task.id()).update();
    }

    void fail(Task task, int attempts, Failure kind, String message) {
        sql.sql("""
                UPDATE provisioning_task SET status = 'FAILED', attempts = ?, failure_kind = ?, last_error = ?,
                    outcome = NULL, outcome_details = NULL, outcome_at = ?, outcome_applied_at = NULL, last_reported_at = NULL
                WHERE id = ?
                """)
                .params(attempts, kind.name(), message, SqlTime.utc(clock.instant()), task.id()).update();
        changed(task.id());
    }

    List<Task> forMembership(UUID id) {
        return sql.sql("SELECT * FROM provisioning_task WHERE membership_id = ? ORDER BY position").param(id)
                .query(this::map).list();
    }

    List<Task> unapplied(int limit) {
        return sql.sql("""
                SELECT * FROM provisioning_task WHERE outcome_at IS NOT NULL AND outcome_applied_at IS NULL
                ORDER BY outcome_at, position LIMIT ?
                """).param(limit).query(this::map).list();
    }

    Optional<Task> outcome(UUID id) {
        return sql.sql(
                "SELECT * FROM provisioning_task WHERE id = ? AND outcome_at IS NOT NULL AND outcome_applied_at IS NULL")
                .param(id).query(this::map).optional();
    }

    Optional<Task> lockUnapplied(UUID id) {
        return sql.sql("""
                SELECT * FROM provisioning_task WHERE id = ? AND outcome_at IS NOT NULL AND outcome_applied_at IS NULL
                FOR UPDATE
                """).param(id).query(this::map).optional();
    }

    void markApplied(UUID id) {
        sql.sql("UPDATE provisioning_task SET outcome_applied_at = ? WHERE id = ?")
                .params(SqlTime.utc(clock.instant()), id).update();
    }

    int requeue(Instant now) {
        return sql
                .sql("""
                        UPDATE provisioning_task SET status = 'PENDING', attempts = 0, next_attempt_at = ?, last_requeued_at = ?,
                            failure_kind = NULL, outcome_at = NULL, outcome_applied_at = NULL
                        WHERE status = 'FAILED' AND failure_kind <> 'USER_GONE'
                            AND (last_requeued_at IS NULL OR (last_requeued_at AT TIME ZONE 'Europe/Berlin')::date
                                < (?::timestamptz AT TIME ZONE 'Europe/Berlin')::date)
                        """)
                .params(SqlTime.utc(now), SqlTime.utc(now), SqlTime.utc(now)).update();
    }

    List<Task> unreported(int limit) {
        return sql.sql("""
                SELECT * FROM provisioning_task WHERE status = 'FAILED' AND last_reported_at IS NULL
                ORDER BY outcome_at, position LIMIT ?
                """).param(limit).query(this::map).list();
    }

    void markReported(UUID id, Instant failureAt, Instant now) {
        sql.sql("""
                UPDATE provisioning_task SET last_reported_at = ? WHERE id = ? AND status = 'FAILED' AND outcome_at = ?
                """).params(SqlTime.utc(now), id, SqlTime.utc(failureAt)).update();
    }

    private void changed(UUID id) {
        events.publishEvent(new ProvisioningEvents.TaskChanged(id));
    }

    private Task map(ResultSet row, int index) throws SQLException {
        var request = new TaskRequest(Type.valueOf(row.getString("type")), row.getString("dedupe_key"),
                row.getString("lane"), row.getObject("membership_id", UUID.class),
                row.getObject("project_id", UUID.class), json.readValue(row.getString("payload"), Payload.class));
        String outcome = row.getString("outcome");
        String data = row.getString("outcome_details");
        Result result = outcome == null ? null
                : data == null ? Result.of(Outcome.valueOf(outcome)) : json.readValue(data, Result.class);
        String failure = row.getString("failure_kind");
        return new Task(row.getObject("id", UUID.class), request, Status.valueOf(row.getString("status")),
                row.getInt("attempts"), result, failure == null ? null : Failure.valueOf(failure),
                row.getString("last_error"), SqlTime.instant(row, "outcome_at"),
                SqlTime.instant(row, "outcome_applied_at"));
    }
}
