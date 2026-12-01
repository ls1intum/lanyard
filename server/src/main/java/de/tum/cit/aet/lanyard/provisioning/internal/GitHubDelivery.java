package de.tum.cit.aet.lanyard.provisioning.internal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A received GitHub webhook delivery. New deliveries come from a native insert that ignores duplicates. */
@Entity
@Table(name = "github_delivery")
class GitHubDelivery {

    @Id
    private String id;

    @Column(nullable = false)
    private Instant receivedAt;

    @Column(nullable = false)
    private String event;

    @JdbcTypeCode(SqlTypes.JSON)
    private String body;

    private byte[] bodyDigest;

    private int attempts;

    private Instant retryAt;

    private Instant failedAt;

    private Instant processedAt;

    protected GitHubDelivery() {
    }

    String id() {
        return id;
    }

    String event() {
        return event;
    }

    String body() {
        return body;
    }

    int attempts() {
        return attempts;
    }

    void processed(Instant at) {
        processedAt = at;
    }
}
