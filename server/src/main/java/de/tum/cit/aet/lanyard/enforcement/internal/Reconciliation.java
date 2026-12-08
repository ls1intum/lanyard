package de.tum.cit.aet.lanyard.enforcement.internal;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.enforcement.Enforcement;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CleanupMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.EnforcementMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationState;
import de.tum.cit.aet.lanyard.organization.OrganizationEvents;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;

/**
 * Runs the access checks of an org (spec 010): read everything, compare, record the findings and, when enforcing,
 * queue the fixes and audit each in the same transaction (FR-004, FR-009).
 */
@Service
class Reconciliation implements Enforcement, DisposableBean {

    private static final System.Logger LOG = System.getLogger(Reconciliation.class.getName());

    private static final Duration DRY_RUN_AGE = Duration.ofHours(24);

    private static final Duration STALE_RUN = Duration.ofHours(1);

    static final Duration RETENTION = Duration.ofDays(90);

    private static final Map<Type, String> AUDIT = Map.of(Type.DELETE_TEAM, "TEAM_DELETED", Type.REMOVE_COLLABORATOR,
            "COLLABORATOR_REMOVED", Type.REMOVE_OUTSIDE_COLLABORATOR, "COLLABORATOR_REMOVED",
            Type.CANCEL_REPO_INVITATION, "INVITATION_CANCELLED", Type.CANCEL_ORG_INVITATION, "INVITATION_CANCELLED",
            Type.REMOVE_TEAM_REPO, "TEAM_ACCESS_REMOVED", Type.SET_TEAM_REPO_ROLE, "TEAM_CORRECTED", Type.ADD_MEMBER,
            "TEAM_CORRECTED", Type.REMOVE_MEMBER, "TEAM_CORRECTED", Type.REMOVE_FROM_ORG, "ORG_MEMBER_REMOVED");

    private final ReconciliationRunRepository runs;

    private final ReconciliationFindingRepository findings;

    private final OrganizationCatalog catalog;

    private final AccessWorkflow access;

    private final ProvisioningCommands provisioning;

    private final AdminAlerts alerts;

    private final AuditLog audit;

    private final JsonMapper json;

    private final Clock clock;

    private final TransactionTemplate transactions;

    private final ExecutorService executor;

    private final URI githubWeb;

    Reconciliation(ReconciliationRunRepository runs, ReconciliationFindingRepository findings,
            OrganizationCatalog catalog, AccessWorkflow access, ProvisioningCommands provisioning, AdminAlerts alerts,
            AuditLog audit, JsonMapper json, Clock clock, PlatformTransactionManager transactionManager,
            @Value("${lanyard.reconciliation.async:true}") boolean async,
            @Value("${lanyard.github.web-url:https://github.com}") URI githubWeb) {
        this.runs = runs;
        this.findings = findings;
        this.catalog = catalog;
        this.access = access;
        this.provisioning = provisioning;
        this.alerts = alerts;
        this.audit = audit;
        this.json = json;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.executor = async ? Executors.newVirtualThreadPerTaskExecutor() : null;
        this.githubWeb = githubWeb;
    }

    @Override
    public void destroy() {
        if (executor != null) {
            executor.shutdown();
        }
    }

    @Override
    public Run startRun(UUID organization, boolean dryRun, UUID actor) {
        var org = catalog.organization(organization, false);
        if (org.state() != OrganizationState.READY) {
            throw DomainProblem.conflict("installation_not_verified");
        }
        if (!dryRun && catalog.enforcementMode(organization) != EnforcementMode.ENFORCING) {
            throw DomainProblem.conflict("dry_run_mode");
        }
        var run = start(organization, dryRun, Trigger.MANUAL, actor);
        if (executor == null) {
            execute(run);
        }
        else {
            executor.execute(() -> execute(run));
        }
        return run(run);
    }

    /** A scheduled or webhook run; returns false while another run of the org is in progress. */
    boolean runScheduled(UUID organization, Trigger trigger) {
        boolean dryRun = catalog.enforcementMode(organization) != EnforcementMode.ENFORCING;
        UUID run;
        try {
            run = start(organization, dryRun, trigger, null);
        }
        catch (DomainProblem busy) {
            return false;
        }
        execute(run);
        return true;
    }

    private UUID start(UUID organization, boolean dryRun, Trigger trigger, UUID actor) {
        Instant now = clock.instant();
        // A run that never finished, for example because the server stopped, no longer blocks the org.
        transactions.executeWithoutResult(
                status -> runs.findByStatusAndStartedAtBefore(RunStatus.RUNNING, now.minus(STALE_RUN))
                        .forEach(stale -> stale.fail(now, "The run did not finish")));
        try {
            return transactions.execute(
                    status -> runs.saveAndFlush(new ReconciliationRun(organization, trigger, dryRun, now, actor)).id());
        }
        catch (DataIntegrityViolationException running) {
            throw DomainProblem.conflict("run_in_progress");
        }
    }

    void execute(UUID id) {
        var run = runs.findById(id).orElseThrow();
        UUID org = run.organizationId();
        try {
            var expectation = catalog.expectation(org);
            var expected = access.expectedTeamMembers(org);
            var exemptions = catalog.exemptions(org);
            var pending = provisioning.pendingWork(expectation.org().id());
            var snapshot = provisioning.snapshot(expectation.org());
            var result = Comparison.compare(expectation, snapshot, expected, exemptions, pending,
                    catalog.cleanupMode(org), access.formerMembers(org));
            if (result.failure() != null) {
                fail(id, org, result.failure());
                return;
            }
            transactions.executeWithoutResult(status -> record(id, org, expectation.org(), result.items(),
                    run.dryRun() || catalog.enforcementMode(org) != EnforcementMode.ENFORCING));
        }
        catch (RuntimeException error) {
            LOG.log(System.Logger.Level.WARNING, "Access check failed: org={0}, error={1}", org,
                    error.getClass().getSimpleName());
            fail(id, org, error instanceof DomainProblem problem && problem.getMessage() != null ? problem.getMessage()
                    : "GitHub could not be read completely");
        }
    }

    private void record(UUID runId, UUID org, ProvisioningCommands.Org githubOrg, List<Comparison.Item> items,
            boolean dryRun) {
        var run = runs.findLockedById(runId).orElse(null);
        if (run == null || run.status() != RunStatus.RUNNING) {
            // The stale-run sweep failed it meanwhile, or its org was removed (spec 017); acting now would be wrong.
            return;
        }
        var counts = new TreeMap<String, Integer>();
        for (var item : items) {
            FindingAction action;
            UUID task = null;
            switch (item.disposition()) {
                case EXEMPT -> action = FindingAction.EXEMPTED;
                case REPORT -> action = FindingAction.REPORTED;
                case WITH_PARENT -> action = dryRun ? FindingAction.REPORTED : FindingAction.REMOVED;
                default -> {
                    if (dryRun) {
                        action = FindingAction.REPORTED;
                    }
                    else {
                        task = provisioning.queue(TaskRequests.enforcement(item.planned(), githubOrg, item.team(),
                                item.repo(), item.user(), item.invitationId(), item.permission()));
                        action = item.planned() == Type.ADD_MEMBER || item.planned() == Type.SET_TEAM_REPO_ROLE
                                ? FindingAction.ADDED
                                : FindingAction.REMOVED;
                    }
                }
            }
            var finding = findings.save(new ReconciliationFinding(runId, item, action, task));
            // A child team deleted with its parent is a deletion too and is audited without a task of its own (SC-005).
            if (task != null || item.disposition() == Comparison.Disposition.WITH_PARENT && !dryRun) {
                audit.append(new AuditLog.Event(null, null, AUDIT.get(item.planned()), org, null,
                        item.subjectType() + ":" + (item.subjectId() == null ? "" : item.subjectId()) + ":"
                                + item.subjectName(),
                        item.repo() == null ? null : item.repo().fullName(), null,
                        "run=" + runId + " finding=" + finding.id() + " kind=" + item.kind()));
            }
            counts.merge(item.kind() + ":" + action, 1, Integer::sum);
        }
        run.complete(clock.instant(), json.writeValueAsString(counts));
    }

    private void fail(UUID id, UUID org, String message) {
        boolean failed = Boolean.TRUE.equals(transactions.execute(status -> {
            var run = runs.findLockedById(id).orElse(null);
            if (run == null || run.status() != RunStatus.RUNNING) {
                return false;
            }
            run.fail(clock.instant(), message);
            return true;
        }));
        if (!failed) {
            return;
        }
        var login = catalog.organization(org, false).login();
        alerts.add("reconciliation:" + id, "The access check of " + login + " failed",
                "Lanyard could not check the access in " + login + " and changed nothing.\nReason: " + message);
    }

    /**
     * Deletes the runs of an org removed from Lanyard with their findings (spec 017), in the removing transaction. The
     * lock waits for a run that is recording its findings; a run still reading GitHub then finds no row and stops.
     */
    @EventListener
    public void organizationDeleted(OrganizationEvents.OrganizationDeleted event) {
        runs.deleteByOrganization(event.organizationId());
    }

    /**
     * Deletes runs older than 90 days with their findings (spec 010 data model). The latest completed dry run of each
     * org stays, because the switch preview reads it. The audit events of the removals stay.
     */
    int purge() {
        var old = runs.findByStartedAtBefore(clock.instant().minus(RETENTION));
        var keep = old.stream().map(ReconciliationRun::organizationId).distinct()
                .flatMap(org -> runs
                        .findFirstByOrganizationIdAndDryRunTrueAndStatusOrderByStartedAtDesc(org, RunStatus.COMPLETED)
                        .stream())
                .map(ReconciliationRun::id).collect(Collectors.toSet());
        var doomed = old.stream().filter(run -> !keep.contains(run.id()) && run.status() != RunStatus.RUNNING).toList();
        transactions.executeWithoutResult(status -> runs.deleteAllInBatch(doomed));
        return doomed.size();
    }

    @Override
    public List<Run> runs(UUID organization) {
        catalog.organization(organization, false);
        return runs.findByOrganizationIdOrderByStartedAtDesc(organization, Limit.of(20)).stream().map(this::view)
                .toList();
    }

    @Override
    public Run run(UUID id) {
        return runs.findById(id).map(this::view).orElseThrow(DomainProblem::notFound);
    }

    @Override
    public List<Finding> findings(UUID run, FindingKind kind, FindingAction action) {
        return findings.findByRunId(run).stream().map(ReconciliationFinding::view)
                .filter(finding -> kind == null || finding.kind() == kind)
                .filter(finding -> action == null || finding.action() == action)
                .sorted(Comparator.comparing(Reconciliation::priority)).toList();
    }

    private static int priority(Finding finding) {
        return switch (finding.plannedAction()) {
            case "DELETE_TEAM" -> 0;
            case "REMOVE_COLLABORATOR", "REMOVE_OUTSIDE_COLLABORATOR" -> 1;
            case "NONE" -> 3;
            default -> 2;
        };
    }

    @Override
    public ModeChange changeMode(UUID organization, EnforcementMode mode, boolean preview, UUID actor) {
        var org = catalog.organization(organization, false);
        if (mode == EnforcementMode.DRY_RUN) {
            if (!preview) {
                // The mode and the dropped tasks change together (US2.6).
                transactions.executeWithoutResult(status -> {
                    catalog.setEnforcementMode(organization, mode, actor);
                    provisioning
                            .cancelPendingWithPrefix(TaskRequests.enforcementPrefix(catalog.githubOrg(organization)));
                });
            }
            return new ModeChange(mode, !preview, null, null, 0, 0, 0, 0, null);
        }
        var latest = runs
                .findFirstByOrganizationIdAndDryRunTrueAndStatusAndStartedAtAfterOrderByStartedAtDesc(organization,
                        RunStatus.COMPLETED, clock.instant().minus(DRY_RUN_AGE))
                .orElseThrow(() -> DomainProblem.conflict("dry_run_required"));
        var items = findings.findByRunId(latest.id()).stream().map(ReconciliationFinding::view).toList();
        if (items.stream().anyMatch(finding -> finding.kind() == FindingKind.BASE_PERMISSION)) {
            throw new DomainProblem(409, "base_permission", "Set the base permission to No permission at "
                    + githubWeb.resolve("/organizations/" + org.login() + "/settings/member_privileges"));
        }
        var planned = items.stream().filter(finding -> finding.action() == FindingAction.REPORTED).toList();
        int teams = count(planned, Set.of("DELETE_TEAM"));
        int people = count(planned,
                Set.of("REMOVE_COLLABORATOR", "REMOVE_OUTSIDE_COLLABORATOR", "REMOVE_MEMBER", "REMOVE_FROM_ORG"));
        int invitations = count(planned, Set.of("CANCEL_REPO_INVITATION", "CANCEL_ORG_INVITATION"));
        int accessRemoved = count(planned, Set.of("REMOVE_TEAM_REPO"));
        if (!preview) {
            catalog.setEnforcementMode(organization, mode, actor);
        }
        return new ModeChange(mode, !preview, latest.id(), latest.startedAt(), teams, people, invitations,
                accessRemoved, null);
    }

    @Override
    public CleanupList cleanupList(UUID organization) {
        catalog.organization(organization, false);
        var mode = catalog.cleanupMode(organization);
        var latest = runs.findFirstByOrganizationIdAndStatusOrderByStartedAtDesc(organization, RunStatus.COMPLETED);
        if (latest.isEmpty()) {
            return new CleanupList(mode, null, null, List.of());
        }
        var former = access.formerMembers(organization);
        var people = findings.findByRunId(latest.get().id()).stream().map(ReconciliationFinding::view)
                .filter(finding -> finding.kind() == FindingKind.ORG_MEMBER_WITHOUT_PROJECT)
                .map(finding -> new CleanupEntry(finding.subjectGithubId(), finding.subjectName(),
                        former.contains(finding.subjectGithubId()), finding.action()))
                .toList();
        return new CleanupList(mode, latest.get().id(), latest.get().startedAt(), people);
    }

    @Override
    public int removeFromOrg(UUID organization, List<Long> githubIds, UUID actor) {
        var list = cleanupList(organization).people().stream()
                .collect(Collectors.toMap(CleanupEntry::githubId, CleanupEntry::login, (left, right) -> left));
        if (githubIds.isEmpty() || !list.keySet().containsAll(githubIds)) {
            throw DomainProblem.invalid("not_on_cleanup_list");
        }
        var githubOrg = catalog.githubOrg(organization);
        transactions.executeWithoutResult(status -> {
            for (Long id : githubIds) {
                var user = new ProvisioningCommands.User(id, list.get(id));
                provisioning.queue(TaskRequests.removeOrg(null, githubOrg, user));
                audit.append(new AuditLog.Event(actor, null, "ORG_MEMBER_REMOVED", organization, null,
                        "USER:" + id + ":" + user.login(), null, null, "cleanup list"));
            }
        });
        return githubIds.size();
    }

    @Override
    public CleanupModeChange changeCleanupMode(UUID organization, CleanupMode mode, boolean preview, UUID actor) {
        var list = cleanupList(organization);
        int remove = mode == CleanupMode.AUTOMATIC
                ? (int) list.people().stream().filter(CleanupEntry::managedBefore).count()
                : 0;
        if (!preview) {
            catalog.setCleanupMode(organization, mode, actor);
        }
        return new CleanupModeChange(mode, !preview, remove);
    }

    private static int count(List<Finding> findings, Set<String> actions) {
        return (int) findings.stream().filter(finding -> actions.contains(finding.plannedAction())).count();
    }

    private Run view(ReconciliationRun run) {
        Map<String, Integer> counts = run.counts() == null ? Map.of()
                : json.readValue(run.counts(), new TypeReference<Map<String, Integer>>() {
                });
        return new Run(run.id(), run.organizationId(), run.trigger(), run.dryRun(), run.status(), run.startedAt(),
                run.finishedAt(), run.startedBy(), run.error(), counts);
    }

}
