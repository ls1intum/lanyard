package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "job_run")
class JobRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Instant startedAt;

    private Instant finishedAt;

    private Boolean succeeded;

    protected JobRun() {
    }

    JobRun(String name, Instant startedAt) {
        this.name = name;
        this.startedAt = startedAt;
    }

    void finish(Instant at, boolean success) {
        this.finishedAt = at;
        this.succeeded = success;
    }
}
