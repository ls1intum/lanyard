package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Payload;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Result;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.JacksonException;

import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubFailure;
import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubTeams;

@Component
class ProvisioningWorker {

    private final Tasks tasks;

    private final InstallationDirectory installations;

    private final GitHubTeams connector;

    private final Clock clock;

    ProvisioningWorker(Tasks tasks, InstallationDirectory installations, GitHubTeams connector, Clock clock) {
        this.tasks = tasks;
        this.installations = installations;
        this.connector = connector;
        this.clock = clock;
    }

    private static final int BACKOFF_STEPS = 6;

    @Transactional
    public boolean executeNext() {
        Optional<Task> candidate = tasks.due();
        if (candidate.isEmpty()) {
            return false;
        }
        Task task = candidate.get();
        if (!tasks.lockLane(task.request().lane())) {
            return false;
        }
        Payload payload = activePayload(task.request().payload());
        if (payload == null) {
            tasks.defer(task, clock.instant().plusSeconds(60), task.attempts(), "GitHub installation is paused");
            return true;
        }
        try {
            Result result = connector.execute(task.request(), payload);
            if (task.request().type() == Type.REMOVE_MEMBER) {
                tasks.stopWatching(task.request().membershipId());
            }
            tasks.finish(task, result);
        }
        catch (GitHubFailure error) {
            if (error.retryAt() != null) {
                tasks.defer(task, error.retryAt(), task.attempts(), error.getMessage());
            }
            else {
                retryOrFail(task, error.kind(), error.getMessage());
            }
        }
        catch (IllegalArgumentException | JacksonException error) {
            retryOrFail(task, null, "GitHub returned an unexpected response");
        }
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void watch(UUID id) {
        tasks.lockInvitation(id).ifPresent(task -> {
            if (!tasks.lockLane(task.request().lane()) || tasks.removalIssued(task.request().membershipId())) {
                return;
            }
            Payload payload = activePayload(task.request().payload());
            if (payload == null) {
                return;
            }
            try {
                connector.watch(task, payload).ifPresent(result -> tasks.finish(task, result));
            }
            catch (GitHubFailure error) {
                if (error.kind() == Failure.USER_GONE) {
                    tasks.fail(task, task.attempts(), error.kind(), error.getMessage());
                }
            }
        });
    }

    private Payload activePayload(Payload payload) {
        return installations.active(payload.org().id())
                .map(org -> new Payload(org, payload.team(), installations.currentRepo(org, payload.repo()),
                        payload.user(), payload.name(), payload.description(), payload.parentTeamId(),
                        payload.permission(), payload.invitationId()))
                .orElse(null);
    }

    private void retryOrFail(Task task, Failure kind, String message) {
        int attempts = task.attempts() + 1;
        if (kind != null || attempts > BACKOFF_STEPS) {
            tasks.fail(task, attempts, kind == null ? Failure.RETRIES_EXHAUSTED : kind, message);
        }
        else {
            tasks.defer(task, clock.instant().plusSeconds(60L << (attempts - 1)), attempts, message);
        }
    }
}
