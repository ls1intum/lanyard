package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A queued GitHub change. New tasks come from a native upsert, so this entity only loads and updates rows. */
@Entity
@Table(name = "provisioning_task")
class ProvisioningTask {

    @Id
    private UUID id;

    @Generated
    @Column(insertable = false, updatable = false)
    private Long position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(nullable = false)
    private String dedupeKey;

    @Column(nullable = false)
    private String lane;

    private UUID membershipId;

    private UUID projectId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private int attempts;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    private String lastError;

    @Enumerated(EnumType.STRING)
    private Failure failureKind;

    @Enumerated(EnumType.STRING)
    private Outcome outcome;

    @JdbcTypeCode(SqlTypes.JSON)
    private String outcomeDetails;

    private Instant outcomeAt;

    private Instant outcomeAppliedAt;

    private Instant lastRequeuedAt;

    private Instant lastReportedAt;

    protected ProvisioningTask() {
    }

    UUID id() {
        return id;
    }

    Type type() {
        return type;
    }

    String dedupeKey() {
        return dedupeKey;
    }

    String lane() {
        return lane;
    }

    UUID membershipId() {
        return membershipId;
    }

    UUID projectId() {
        return projectId;
    }

    String payload() {
        return payload;
    }

    long position() {
        return position;
    }

    Instant nextAttemptAt() {
        return nextAttemptAt;
    }

    Instant lastRequeuedAt() {
        return lastRequeuedAt;
    }

    Instant lastReportedAt() {
        return lastReportedAt;
    }

    Status status() {
        return status;
    }

    int attempts() {
        return attempts;
    }

    String lastError() {
        return lastError;
    }

    Failure failureKind() {
        return failureKind;
    }

    Outcome outcome() {
        return outcome;
    }

    String outcomeDetails() {
        return outcomeDetails;
    }

    Instant outcomeAt() {
        return outcomeAt;
    }

    Instant outcomeAppliedAt() {
        return outcomeAppliedAt;
    }

    void cancel(Instant at) {
        status = Status.DONE;
        outcome = Outcome.CANCELLED;
        outcomeDetails = null;
        failureKind = null;
        lastError = null;
        outcomeAt = at;
        outcomeAppliedAt = null;
    }

    void finish(Outcome result, String details, Instant at) {
        status = Status.DONE;
        outcome = result;
        outcomeDetails = details;
        outcomeAt = at;
        outcomeAppliedAt = null;
        lastError = null;
        failureKind = null;
    }

    void defer(Instant next, int attemptCount, String message) {
        nextAttemptAt = next;
        attempts = attemptCount;
        lastError = message;
    }

    void fail(int attemptCount, Failure kind, String message, Instant at) {
        status = Status.FAILED;
        attempts = attemptCount;
        failureKind = kind;
        lastError = message;
        outcome = null;
        outcomeDetails = null;
        outcomeAt = at;
        outcomeAppliedAt = null;
        lastReportedAt = null;
    }

    void markApplied(Instant at) {
        outcomeAppliedAt = at;
    }
}
