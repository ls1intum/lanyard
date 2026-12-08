package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionSubject;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A team or person that keeps its access until {@code endsAt} although enforcement would remove it (LEG-1). */
@Entity
@Table(name = "legacy_exemption")
class LegacyExemption extends AssignedIdEntity<UUID> {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExemptionSubject subjectType;

    @Column(nullable = false)
    private long githubId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Instant endsAt;

    @Column(nullable = false)
    private String reason;

    @Column(nullable = false)
    private UUID createdBy;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant endedAt;

    protected LegacyExemption() {
    }

    LegacyExemption(UUID organizationId, ExemptionSubject subjectType, long githubId, String name, Instant endsAt,
            String reason, UUID createdBy, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.organizationId = organizationId;
        this.subjectType = subjectType;
        this.githubId = githubId;
        this.name = name;
        this.endsAt = endsAt;
        this.reason = reason;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    @Override
    public UUID getId() {
        return id;
    }

    UUID organizationId() {
        return organizationId;
    }

    ExemptionSubject subjectType() {
        return subjectType;
    }

    long githubId() {
        return githubId;
    }

    String name() {
        return name;
    }

    Instant endsAt() {
        return endsAt;
    }

    String reason() {
        return reason;
    }

    UUID createdBy() {
        return createdBy;
    }

    Instant createdAt() {
        return createdAt;
    }

    Instant endedAt() {
        return endedAt;
    }

    void change(Instant end, String newReason) {
        this.endsAt = end;
        this.reason = newReason;
    }

    void end(Instant at) {
        this.endedAt = at;
    }
}
