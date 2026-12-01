package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "server_start")
class ServerStart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant startedAt;

    @Column(nullable = false)
    private String version;

    @Column(nullable = false)
    private String commitHash;

    protected ServerStart() {
    }

    ServerStart(Instant startedAt, String version, String commitHash) {
        this.startedAt = startedAt;
        this.version = version;
        this.commitHash = commitHash;
    }
}
