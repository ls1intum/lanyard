package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.enforcement.Enforcement.RunStatus;
import static de.tum.cit.aet.lanyard.enforcement.Enforcement.Trigger;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "reconciliation_run")
class ReconciliationRun {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Trigger trigger;

    @Column(nullable = false)
    private boolean dryRun;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RunStatus status;

    @Column(nullable = false)
    private Instant startedAt;

    private Instant finishedAt;

    private UUID startedBy;

    private String error;

    @JdbcTypeCode(SqlTypes.JSON)
    private String counts;

    protected ReconciliationRun() {
    }

    ReconciliationRun(UUID organizationId, Trigger trigger, boolean dryRun, Instant startedAt, UUID startedBy) {
        this.id = UUID.randomUUID();
        this.organizationId = organizationId;
        this.trigger = trigger;
        this.dryRun = dryRun;
        this.status = RunStatus.RUNNING;
        this.startedAt = startedAt;
        this.startedBy = startedBy;
    }

    UUID id() {
        return id;
    }

    UUID organizationId() {
        return organizationId;
    }

    Trigger trigger() {
        return trigger;
    }

    boolean dryRun() {
        return dryRun;
    }

    RunStatus status() {
        return status;
    }

    Instant startedAt() {
        return startedAt;
    }

    Instant finishedAt() {
        return finishedAt;
    }

    UUID startedBy() {
        return startedBy;
    }

    String error() {
        return error;
    }

    String counts() {
        return counts;
    }

    void complete(Instant at, String countsJson) {
        this.status = RunStatus.COMPLETED;
        this.finishedAt = at;
        this.counts = countsJson;
    }

    void fail(Instant at, String message) {
        this.status = RunStatus.FAILED;
        this.finishedAt = at;
        this.error = message;
    }
}
