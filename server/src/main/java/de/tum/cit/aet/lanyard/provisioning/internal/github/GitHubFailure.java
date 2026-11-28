package de.tum.cit.aet.lanyard.provisioning.internal.github;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import java.time.Instant;

public final class GitHubFailure extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int status;
    private final Instant retryAt;
    private final Failure kind;

    GitHubFailure(int status, Instant retryAt, Failure kind, String message) {
        super(message);
        this.status = status;
        this.retryAt = retryAt;
        this.kind = kind;
    }

    public int status() { return status; }
    public Instant retryAt() { return retryAt; }
    public Failure kind() { return kind; }

    static GitHubFailure missing(Failure kind, String message) {
        return new GitHubFailure(404, null, kind, message);
    }

    static GitHubFailure waiting(Instant next, String message) {
        return new GitHubFailure(0, next, null, message);
    }
}
