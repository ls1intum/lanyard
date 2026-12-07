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

    @Column(name = "membership_id")
    private UUID membership;

    private String justification;

    private String reason;

    @Column(nullable = false)
    private boolean awaitsAcceptance;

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

    /** A pending request for access of the given duration, or until the given end (spec 008 FR-004). */
    static AccessGrant requested(UUID user, UUID project, Instant at, Period duration, Instant endsAt,
            String justification) {
        var grant = new AccessGrant(user, project, Origin.REQUESTED, Kind.NEW, RequestStatus.PENDING, at);
        grant.duration = duration;
        grant.endsAt = endsAt;
        grant.justification = justification;
        return grant;
    }

    /** A pending extension of a membership with its fixed resulting end (spec 008 FR-007). */
    static AccessGrant extension(UUID user, UUID project, Instant at, UUID membership, Instant endsAt,
            String justification) {
        var grant = new AccessGrant(user, project, Origin.REQUESTED, Kind.RENEW, RequestStatus.PENDING, at);
        grant.membership = membership;
        grant.endsAt = endsAt;
        grant.justification = justification;
        return grant;
    }

    /** A direct grant that waits for the person's acceptance at their next sign-in (spec 014, DD-36). */
    static AccessGrant direct(UUID user, UUID project, UUID actor, Instant at, Period duration, Instant endsAt,
            String reason) {
        var grant = new AccessGrant(user, project, Origin.ASSIGNED, Kind.NEW, RequestStatus.APPROVED, at);
        grant.decidedAt = at;
        grant.decidedBy = actor;
        grant.duration = duration;
        grant.endsAt = endsAt;
        grant.reason = reason;
        grant.awaitsAcceptance = true;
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

    void link(UUID membershipId) {
        this.membership = membershipId;
    }

    void reason(String text) {
        this.reason = text;
    }

    /** The person accepted a direct grant; its membership now exists. */
    void accepted(UUID membershipId) {
        this.awaitsAcceptance = false;
        this.membership = membershipId;
    }

    /** Withdrawn by the requester, or cancelled by a maintainer, a lapse or an offboarding. */
    void close(RequestStatus closed, Instant at) {
        this.status = closed;
        this.awaitsAcceptance = false;
        if (closed == RequestStatus.CANCELLED || decidedAt == null) {
            this.decidedAt = at;
        }
    }

    /** An approval with another end date replaces the requested period (spec 008 FR-006). */
    void fixEnd(Instant end) {
        this.duration = null;
        this.endsAt = end;
    }

    void decide(RequestStatus decision, Instant at, UUID actor, String comment) {
        this.status = decision;
        this.decidedAt = at;
        this.decidedBy = actor;
        this.rejectionComment = comment;
    }
}
