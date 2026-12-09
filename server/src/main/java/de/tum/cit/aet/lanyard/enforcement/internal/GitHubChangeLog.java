package de.tum.cit.aet.lanyard.enforcement.internal;

import java.util.HashMap;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.enforcement.GitHubChanges;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.RunFilter;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRun;

@Component
class GitHubChangeLog implements GitHubChanges {

    private final ProvisioningCommands tasks;

    private final OrganizationCatalog catalog;

    GitHubChangeLog(ProvisioningCommands tasks, OrganizationCatalog catalog) {
        this.tasks = tasks;
        this.catalog = catalog;
    }

    @Override
    public GitHubChangePage list(Filter filter, int page, int size) {
        var result = tasks.taskRuns(RunFilter.valueOf(filter.name()), page, size);
        var projects = new HashMap<UUID, Optional<String>>();
        var items = result.items().stream().map(run -> change(run, projects)).toList();
        return new GitHubChangePage(items, result.total(), page, size, result.failed(), result.retrying(),
                result.queued(), result.maxAttempts());
    }

    private GitHubChange change(TaskRun run, HashMap<UUID, Optional<String>> projects) {
        var task = run.task();
        var request = task.request();
        var payload = request.payload();
        State state = switch (task.status()) {
            case FAILED -> State.FAILED;
            case DONE -> State.DONE;
            case PENDING -> task.lastError() == null ? State.QUEUED : State.RETRYING;
        };
        String project = request.projectId() == null ? null
                : projects.computeIfAbsent(request.projectId(),
                        id -> catalog.findProject(id).map(OrganizationCatalog.Project::name)).orElse(null);
        return new GitHubChange(task.id(), run.position(), request.type().name(), state,
                task.result() == null ? null : task.result().outcome().name(),
                task.failure() == null ? null : task.failure().name(), task.attempts(), task.lastError(),
                task.status() == Status.PENDING ? run.nextAttemptAt() : null, task.outcomeAt(), run.lastRequeuedAt(),
                run.lastReportedAt(), payload.org() == null ? null : payload.org().login(),
                payload.team() == null ? null : payload.team().slug(),
                payload.repo() == null ? null : payload.repo().fullName(),
                payload.user() == null ? null : payload.user().login(), request.projectId(), project,
                request.membershipId());
    }
}
