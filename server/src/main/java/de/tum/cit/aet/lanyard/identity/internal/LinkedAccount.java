package de.tum.cit.aet.lanyard.identity.internal;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/** Inserted by {@link LinkedAccountRepository#insertIfAbsent} and never changed. */
@Entity
@Immutable
@Table(name = "linked_account")
class LinkedAccount {

    @Id
    private UUID userId;

    @Column(nullable = false)
    private long githubId;

    @Column(nullable = false)
    private String login;

    @Column(nullable = false)
    private Instant linkedAt;

    protected LinkedAccount() {
    }
}
