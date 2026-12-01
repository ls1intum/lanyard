package de.tum.cit.aet.lanyard.access.internal;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/** The code of conduct text that a requester accepted with a request. */
@Entity
@Immutable
@Table(name = "conduct_acceptance")
class ConductAcceptance {

    @Id
    private UUID grantId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grant_id")
    private AccessGrant grant;

    @Column(nullable = false)
    private Instant acceptedAt;

    @Column(nullable = false)
    private String sourceUrl;

    @Column(nullable = false)
    private String sha256;

    protected ConductAcceptance() {
    }

    ConductAcceptance(AccessGrant grant, Instant acceptedAt, String sourceUrl, String sha256) {
        this.grant = grant;
        this.acceptedAt = acceptedAt;
        this.sourceUrl = sourceUrl;
        this.sha256 = sha256;
    }

    Instant acceptedAt() {
        return acceptedAt;
    }
}
