package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ConductHealth;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ConductText;

import java.net.URI;
import java.time.Instant;
import java.util.Optional;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The single stored copy of the code of conduct and the outcome of the latest fetch. */
@Entity
@Table(name = "conduct_copy")
class ConductCopy {

    /** The table holds at most one row, whose key is always true. */
    static final Boolean SINGLETON = Boolean.TRUE;

    @Id
    private Boolean singleton;

    private String html;

    @Column(nullable = false)
    private String sourceUrl;

    private String sha256;

    private Instant fetchedAt;

    private String lastError;

    private Instant firstAttemptAt;

    protected ConductCopy() {
    }

    ConductCopy(String sourceUrl, Instant firstAttemptAt) {
        this.singleton = SINGLETON;
        this.sourceUrl = sourceUrl;
        this.firstAttemptAt = firstAttemptAt;
    }

    void fetched(String newHtml, String newSourceUrl, String digest, Instant at) {
        this.html = newHtml;
        this.sourceUrl = newSourceUrl;
        this.sha256 = digest;
        this.fetchedAt = at;
        this.lastError = null;
    }

    void failed(String error) {
        this.lastError = error;
    }

    /** Empty until a fetch has succeeded. */
    Optional<ConductText> text() {
        return fetchedAt == null ? Optional.empty()
                : Optional.of(new ConductText(html, URI.create(sourceUrl), sha256, fetchedAt));
    }

    ConductHealth health() {
        return new ConductHealth(URI.create(sourceUrl), fetchedAt, lastError, firstAttemptAt);
    }
}
