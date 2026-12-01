package de.tum.cit.aet.lanyard.provisioning.internal.github;

import java.time.Instant;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;

public final class GitHubFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;

    private final Instant retryAt;

    private final Failure kind;

    private final String detail;

    GitHubFailure(int status, Instant retryAt, Failure kind, String message) {
        this(status, retryAt, kind, message, "");
    }

    GitHubFailure(int status, Instant retryAt, Failure kind, String message, String detail) {
        super(message);
        this.status = status;
        this.retryAt = retryAt;
        this.kind = kind;
        this.detail = detail == null ? "" : detail;
    }

    public int status() {
        return status;
    }

    public Instant retryAt() {
        return retryAt;
    }

    public Failure kind() {
        return kind;
    }

    /** GitHub's error text from the response body: the message and each error's field, code and message. */
    String detail() {
        return detail;
    }

    static GitHubFailure missing(Failure kind, String message) {
        return new GitHubFailure(404, null, kind, message);
    }

    static GitHubFailure waiting(Instant next, String message) {
        return new GitHubFailure(0, next, null, message);
    }
}
