package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;

import java.time.Instant;
import java.time.Period;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;

/**
 * Field names match {@link GrantStore.Grant}, so repository queries can return it directly. Updates write only the
 * changed columns.
 */
@Entity
@DynamicUpdate
@Table(name = "access_grant")
class AccessGrant {

    enum Origin {
        REQUESTED, ASSIGNED
    }

    enum Kind {
        NEW, RENEW
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID user;

    @Column(name = "project_id", nullable = false)
    private UUID project;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Origin origin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RequestStatus status;

    @Column(nullable = false)
    private Instant requestedAt;

    private Instant decidedAt;

    private UUID decidedBy;

    private String rejectionComment;

    @Convert(converter = PeriodConverter.class)
    private Period duration;

    private Instant endsAt;

    protected AccessGrant() {
    }

    /** An approved grant that a platform admin assigns without a request. */
    static AccessGrant assigned(UUID user, UUID project, UUID actor, Instant at, Instant endsAt, boolean renewal) {
        var grant = new AccessGrant(user, project, Origin.ASSIGNED, renewal ? Kind.RENEW : Kind.NEW,
                RequestStatus.APPROVED, at);
        grant.decidedAt = at;
        grant.decidedBy = actor;
        grant.endsAt = endsAt;
        return grant;
    }

    /** A pending request for access of the given duration. */
    static AccessGrant requested(UUID user, UUID project, Instant at, Period duration) {
        var grant = new AccessGrant(user, project, Origin.REQUESTED, Kind.NEW, RequestStatus.PENDING, at);
        grant.duration = duration;
        return grant;
    }

    private AccessGrant(UUID user, UUID project, Origin origin, Kind kind, RequestStatus status, Instant requestedAt) {
        this.user = user;
        this.project = project;
        this.origin = origin;
        this.kind = kind;
        this.status = status;
        this.requestedAt = requestedAt;
    }

    UUID id() {
        return id;
    }

    void decide(RequestStatus decision, Instant at, UUID actor, String comment) {
        this.status = decision;
        this.decidedAt = at;
        this.decidedBy = actor;
        this.rejectionComment = comment;
    }
}
