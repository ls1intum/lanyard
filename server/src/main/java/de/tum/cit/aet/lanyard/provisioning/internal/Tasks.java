package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Payload;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Result;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.RunFilter;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRequest;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRun;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRunPage;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

@Component
class Tasks {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private final ProvisioningTaskRepository tasks;

    private final JsonMapper json;

    private final Clock clock;

    private final ApplicationEventPublisher events;

    Tasks(ProvisioningTaskRepository tasks, JsonMapper json, Clock clock, ApplicationEventPublisher events) {
        this.tasks = tasks;
        this.json = json;
        this.clock = clock;
        this.events = events;
    }

    @Transactional
    UUID queue(TaskRequest request) {
        // A membership is added once. Enforcement re-adds a person each time they drift again (spec 010 FR-007).
        if (request.type() == Type.ADD_MEMBER && request.membershipId() != null) {
            var previous = tasks.findFirstByDedupeKeyOrderByPositionDesc(request.dedupeKey());
            if (previous.isPresent() && previous.get().status() == Status.DONE) {
                return previous.get().id();
            }
        }
        tasks.queueOpen(UUID.randomUUID(), request.type().name(), request.dedupeKey(), request.lane(),
                request.membershipId(), request.projectId(), json.writeValueAsString(request.payload()),
                clock.instant());
        return tasks.findPendingId(request.dedupeKey());
    }

    @Transactional
    boolean cancel(String key) {
        var open = tasks.findByDedupeKeyAndStatusIn(key, List.of(Status.PENDING, Status.FAILED));
        Instant now = clock.instant();
        open.forEach(task -> task.cancel(now));
        open.forEach(task -> changed(task.id()));
        return !open.isEmpty();
    }

    int cancelWithPrefix(String prefix) {
        var keys = tasks.findByDedupeKeyStartingWithAndStatusIn(prefix, List.of(Status.PENDING, Status.FAILED)).stream()
                .map(ProvisioningTask::dedupeKey).distinct().toList();
        keys.forEach(this::cancel);
        return keys.size();
    }

    /** Cancels every open task of the GitHub org and stops watching its invitations (spec 017). */
    @Transactional
    int cancelOrg(long org) {
        Instant now = clock.instant();
        var open = tasks.findAllById(tasks.findOpenIds(org));
        open.forEach(task -> task.cancel(now));
        open.forEach(task -> changed(task.id()));
        tasks.cancelWatchedInvitations(org, now);
        return open.size();
    }

    List<Payload> openPayloads(long org) {
        return tasks.findOpenPayloads(org).stream().map(payload -> json.readValue(payload, Payload.class)).toList();
    }

    Optional<Task> due() {
        return tasks.findDue(clock.instant(), Limit.of(1)).stream().findFirst().map(this::map);
    }

    List<UUID> invitations(Long org) {
        return tasks.findByStatusAndOutcomeOrderByPosition(Status.DONE, Outcome.INVITED).stream()
                .filter(task -> org == null || json.readValue(task.payload(), Payload.class).org().id() == org)
                .map(ProvisioningTask::id).toList();
    }

    boolean lockLane(String lane) {
        return tasks.tryLockLane(lane);
    }

    boolean removalIssued(UUID membership) {
        return tasks.existsByMembershipIdAndType(membership, Type.REMOVE_MEMBER);
    }

    Optional<Task> lockInvitation(UUID id) {
        return tasks.findByIdAndStatusAndOutcome(id, Status.DONE, Outcome.INVITED).map(this::map);
    }

    void stopWatching(UUID membershipId) {
        tasks.cancelInvitations(membershipId, clock.instant());
    }

    @Transactional
    void finish(Task task, Result result) {
        tasks.findById(task.id())
                .ifPresent(row -> row.finish(result.outcome(), json.writeValueAsString(result), clock.instant()));
        changed(task.id());
    }

    @Transactional
    void defer(Task task, Instant next, int attempts, String message) {
        tasks.findById(task.id()).ifPresent(row -> row.defer(next, attempts, message));
    }

    @Transactional
    void fail(Task task, int attempts, Failure kind, String message) {
        tasks.findById(task.id()).ifPresent(row -> row.fail(attempts, kind, message, clock.instant()));
        changed(task.id());
    }

    /** The newest task of the type for each membership. */
    Map<UUID, Task> latest(Collection<UUID> memberships, Type type) {
        var result = new HashMap<UUID, Task>();
        if (!memberships.isEmpty()) {
            tasks.findByMembershipIdInAndTypeOrderByPosition(memberships, type)
                    .forEach(task -> result.put(task.membershipId(), map(task)));
        }
        return result;
    }

    boolean anyOpen(Collection<UUID> membershipIds) {
        return tasks.existsByMembershipIdInAndStatusIn(membershipIds, List.of(Status.PENDING, Status.FAILED));
    }

    int delete(Collection<UUID> membershipIds) {
        return tasks.deleteByMembershipIds(membershipIds);
    }

    List<Task> forMembership(UUID id) {
        return tasks.findByMembershipIdOrderByPosition(id).stream().map(this::map).toList();
    }

    List<Task> unapplied(int limit) {
        return tasks.findUnapplied(Limit.of(limit)).stream().map(this::map).toList();
    }

    Optional<Task> outcome(UUID id) {
        return tasks.findByIdAndOutcomeAtIsNotNullAndOutcomeAppliedAtIsNull(id).map(this::map);
    }

    Optional<Task> lockUnapplied(UUID id) {
        return tasks.lockUnapplied(id).map(this::map);
    }

    @Transactional
    void markApplied(UUID id) {
        tasks.findById(id).ifPresent(row -> row.markApplied(clock.instant()));
    }

    int requeue(Instant now) {
        Instant today = LocalDate.ofInstant(now, BERLIN).atStartOfDay(BERLIN).toInstant();
        return tasks.requeueFailed(now, today);
    }

    List<Task> unreported(int limit) {
        return tasks.findUnreported(Limit.of(limit)).stream().map(this::map).toList();
    }

    void markReported(UUID id, Instant failureAt, Instant now) {
        tasks.markReported(id, failureAt, now);
    }

    @Transactional(readOnly = true)
    TaskRunPage runs(RunFilter filter, int page, int size) {
        boolean all = filter == RunFilter.ALL;
        boolean attention = filter == RunFilter.ATTENTION;
        var found = tasks.findRuns(all || attention || filter == RunFilter.FAILED,
                all || attention || filter == RunFilter.RETRYING, all || filter == RunFilter.QUEUED,
                all || filter == RunFilter.DONE, PageRequest.of(page, size));
        var items = found.getContent().stream().map(row -> new TaskRun(map(row), row.position(), row.nextAttemptAt(),
                row.lastRequeuedAt(), row.lastReportedAt())).toList();
        long retrying = tasks.countByStatusAndLastErrorIsNotNull(Status.PENDING);
        return new TaskRunPage(items, found.getTotalElements(), tasks.countByStatus(Status.FAILED), retrying,
                tasks.countByStatus(Status.PENDING) - retrying, ProvisioningWorker.BACKOFF_STEPS + 1);
    }

    private void changed(UUID id) {
        events.publishEvent(new ProvisioningEvents.TaskChanged(id));
    }

    private Task map(ProvisioningTask row) {
        var request = new TaskRequest(row.type(), row.dedupeKey(), row.lane(), row.membershipId(), row.projectId(),
                json.readValue(row.payload(), Payload.class));
        Result result = row.outcome() == null ? null
                : row.outcomeDetails() == null ? Result.of(row.outcome())
                        : json.readValue(row.outcomeDetails(), Result.class);
        return new Task(row.id(), request, row.status(), row.attempts(), result, row.failureKind(), row.lastError(),
                row.outcomeAt(), row.outcomeAppliedAt());
    }
}
