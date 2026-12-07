package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

import de.tum.cit.aet.lanyard.platform.AuditLog;

@Entity
@Immutable
@Table(name = "audit_event")
class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant occurredAt;

    @Column(nullable = false)
    private String actorType;

    private UUID actorId;

    private UUID affectedUserId;

    @Column(nullable = false)
    private String action;

    private UUID organizationId;

    private UUID projectId;

    private String subject;

    private String oldValue;

    private String newValue;

    private String details;

    protected AuditEvent() {
    }

    AuditLog.Entry entry() {
        return new AuditLog.Entry(id, occurredAt, actorType, actorId, affectedUserId, action, organizationId, projectId,
                subject, oldValue, newValue, details);
    }

    AuditEvent(Instant occurredAt, AuditLog.Event event) {
        this.occurredAt = occurredAt;
        this.actorType = event.actor() == null ? "SYSTEM" : "USER";
        this.actorId = event.actor();
        this.affectedUserId = event.affectedUser();
        this.action = event.action();
        this.organizationId = event.organization();
        this.projectId = event.project();
        this.subject = event.subject();
        this.oldValue = event.oldValue();
        this.newValue = event.newValue();
        this.details = event.details();
    }
}
