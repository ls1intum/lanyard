package de.tum.cit.aet.lanyard.organization.internal;

import java.net.URI;
import java.text.Normalizer;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationEvents;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.GitHubOrg;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Repo;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;

@Service
class CatalogService implements OrganizationCatalog {

    private static final List<String> TUTORIAL = List.of("Sign in to GitHub as an owner of the organization.",
            "Open the installation link and choose the organization.",
            "Select All repositories and keep the requested Members, Administration and Metadata permissions.",
            "Click Install. Lanyard will verify the installation in the background.",
            "Ask your Lanyard platform admin to check the installation status.");

    private final CatalogQueries catalog;

    private final GitHubOrganizationRepository orgs;

    private final CatalogProjectRepository projects;

    private final GitHubResourceRepository resources;

    private final GitHubTeamRepository teams;

    private final GitHubRepositoryRepository repositories;

    private final ProvisioningCommands github;

    private final AuditLog audit;

    private final Clock clock;

    private final ApplicationEventPublisher events;

    private final OwnerReads ownerReads;

    private final EnforcementSettings enforcement;

    private final LegacyExemptionRepository exemptions;

    private final URI githubWeb;

    private final URI installUrl;

    CatalogService(CatalogQueries catalog, GitHubOrganizationRepository orgs, CatalogProjectRepository projects,
            GitHubResourceRepository resources, GitHubTeamRepository teams, GitHubRepositoryRepository repositories,
            ProvisioningCommands github, AuditLog audit, Clock clock, ApplicationEventPublisher events,
            OwnerReads ownerReads, EnforcementSettings enforcement, LegacyExemptionRepository exemptions,
            @Value("${lanyard.github.web-url:https://github.com}") URI githubWeb,
            @Value("${lanyard.github.app-slug}") String appSlug) {
        this.catalog = catalog;
        this.orgs = orgs;
        this.projects = projects;
        this.resources = resources;
        this.teams = teams;
        this.repositories = repositories;
        this.github = github;
        this.audit = audit;
        this.clock = clock;
        this.events = events;
        this.ownerReads = ownerReads;
        this.enforcement = enforcement;
        this.exemptions = exemptions;
        this.githubWeb = githubWeb;
        if (!appSlug.matches("[a-zA-Z0-9-]{1,100}")) {
            throw new IllegalArgumentException("lanyard.github.app-slug is invalid");
        }
        installUrl = githubWeb.resolve("/apps/" + appSlug + "/installations/new");
    }

    @Override
    public List<OrganizationSummary> organizations() {
        return catalog.orgs().stream().map(
                org -> new OrganizationSummary(org.id(), org.login(), org.state(), Math.toIntExact(org.projectCount())))
                .toList();
    }

    @Override
    public OrganizationDetails organization(UUID id, boolean details) {
        var org = catalog.org(id);
        return new OrganizationDetails(id, org.login(), org.state(), Math.toIntExact(org.projectCount()),
                details ? org.githubId() : null, details
                        ? new InstallationView(installUrl, org.installationId(), org.checkedAt(), org.problem(),
                                TUTORIAL)
                        : null);
    }

    @Override
    @Transactional
    public OrganizationDetails link(String login, UUID actor) {
        if (login == null || !login.strip().matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}")) {
            throw DomainProblem.invalid("github_org_not_found");
        }
        GitHubOrg resolved = github.resolveOrg(login.strip());
        UUID id = UUID.randomUUID();
        if (orgs.existsByGithubId(resolved.id())) {
            throw DomainProblem.conflict("org_already_linked");
        }
        try {
            orgs.saveAndFlush(new GitHubOrganization(id, resolved.id(), resolved.login()));
        }
        catch (DataIntegrityViolationException raced) {
            // A concurrent link of the same organization won the unique github_id.
            throw DomainProblem.conflict("org_already_linked");
        }
        audit.append(new AuditLog.Event(actor, null, "ORG_LINKED", id, null, resolved.login(), null, null, null));
        return organization(id, true);
    }

    @Override
    @Transactional
    public OrganizationDetails verify(UUID id, UUID actor) {
        catalog.lockOrg(id);
        verifyLocked(catalog.org(id), actor);
        return organization(id, true);
    }

    private void verifyLocked(CatalogQueries.Organization org, UUID actor) {
        var installation = github.findOrgInstallation(org.login()).orElse(null);
        InstallationProblem problem = InstallationChecks.check(org.githubId(), installation);
        if (problem == null) {
            github.registerInstallation(installation.id(), org.githubId(), org.login());
            installState(org, installation.id(), null, actor);
            ownerReads.readQuietly(org.id());
        }
        else {
            if (org.installationId() != null) {
                github.pauseInstallation(org.installationId(), org.githubId());
            }
            installState(org, org.installationId(), problem, actor);
            if (org.state() == OrganizationState.READY) {
                events.publishEvent(new ProvisioningEvents.InstallationChanged(org.installationId(), org.githubId(),
                        org.login(), "verification_failed"));
            }
        }
    }

    private void installState(CatalogQueries.Organization org, Long installationId, InstallationProblem problem,
            UUID actor) {
        String state = problem == null ? "READY" : "PROBLEM";
        if (org.state().name().equals(state) && Objects.equals(org.installationId(), installationId)
                && org.problem() == problem) {
            return;
        }
        orgs.findById(org.id()).orElseThrow(DomainProblem::notFound).recordCheck(installationId, problem,
                clock.instant());
        audit.append(new AuditLog.Event(actor, null, problem == null ? "INSTALLATION_VERIFIED" : "INSTALLATION_FAILED",
                org.id(), null, org.login(), org.state().name(), state, problem == null ? null : problem.name()));
    }

    @EventListener
    @Order(0)
    public void installationEvent(ProvisioningEvents.InstallationChanged event) {
        if ("verification_failed".equals(event.action())) {
            return;
        }
        catalog.orgByGitHubId(event.orgId()).ifPresent(org -> {
            catalog.lockOrg(org.id());
            verifyLocked(catalog.org(org.id()), null);
        });
    }

    @EventListener
    @Transactional
    public void rename(ProvisioningEvents.GitHubChanged event) {
        if (!"renamed".equals(event.action())) {
            return;
        }
        if ("organization".equals(event.event())) {
            String login = event.body().path("organization").path("login").asString("");
            if (login.matches("[A-Za-z0-9-]{1,39}")) {
                orgs.findByGithubId(event.orgId()).ifPresent(org -> org.rename(login));
                repositories.findInOrganization(event.orgId()).forEach(repository -> repository.renameOwner(login));
            }
        }
        if ("repository".equals(event.event())) {
            var repo = event.body().path("repository");
            String fullName = repo.required("full_name").asString();
            repositories.findInOrganization(event.orgId(), repo.required("id").asLong())
                    .forEach(repository -> repository.rename(fullName));
        }
    }

    @Override
    public List<OrgRepository> repositories(UUID orgId) {
        return github.listRepositories(verified(catalog.org(orgId))).stream()
                .map(repo -> new OrgRepository(repo.id(), repo.fullName(), catalog.mappings(orgId, repo.id())))
                .toList();
    }

    @Override
    public List<Project> projects(UUID orgId) {
        return catalog.projects(orgId);
    }

    @Override
    public Project project(UUID id) {
        return catalog.project(id);
    }

    @Override
    public void lockProject(UUID id) {
        catalog.lockProject(id);
    }

    private record Plan(ProjectSetupPreview preview, List<Repo> repositories, String errorCode) {
    }

    @Override
    public ProjectSetupPreview preview(UUID org, CreateProject body) {
        return plan(catalog.org(org), body).preview();
    }

    @Override
    @Transactional
    public Project create(UUID id, CreateProject body, UUID actor) {
        catalog.lockOrg(id);
        var org = catalog.org(id);
        Plan plan = plan(org, body);
        if (plan.errorCode() != null) {
            String detail = String.join(". ", plan.preview().refusals());
            boolean conflict = Set.of("team_exists", "project_name_taken", "installation_not_verified")
                    .contains(plan.errorCode());
            throw new DomainProblem(conflict ? 409 : 422, plan.errorCode(), detail);
        }
        UUID project = UUID.randomUUID();
        projects.save(new CatalogProject(project, id, body.name().strip(), body.description().strip(),
                !Boolean.FALSE.equals(body.acceptsRequests())));
        resources.save(new GitHubResource(project));
        for (TeamPlan team : plan.preview().teams()) {
            teams.save(new GitHubTeam(project, id, team.role(), team.name(), team.slug()));
            github.queue(TaskRequests.createTeam(project, githubOrg(id),
                    new Team(null, team.slug(), team.role().name()), team.name()));
        }
        plan.repositories().forEach(repo -> insertRepo(project, repo));
        audit.append(new AuditLog.Event(actor, null, "PROJECT_CREATED", id, project, body.name(), null, null, null));
        return project(project);
    }

    private Plan plan(CatalogQueries.Organization org, CreateProject body) {
        String slug = slug(body.name());
        var teams = List.of(teamPlan(Role.DEVELOPER, body.developersTeamName(), slug + "-developers"),
                teamPlan(Role.MAINTAINER, body.maintainersTeamName(), slug + "-maintainers"));
        var warnings = new ArrayList<String>();
        Map<String, String> refusals = new LinkedHashMap<>();
        if (org.state() != OrganizationState.READY) {
            refusals.put("installation_not_verified", "Check the GitHub App installation first");
            return makePlan(teams, warnings, refusals, List.of());
        }
        if (catalog.projects(org.id()).stream()
                .anyMatch(project -> project.name().equalsIgnoreCase(body.name().strip()))) {
            refusals.put("project_name_taken", "A project already uses this name");
        }
        if (teams.getFirst().slug().equals(teams.getLast().slug())
                || teams.stream().anyMatch(team -> team.slug().isBlank())) {
            refusals.put("invalid_team_names", "Enter two different GitHub team names");
        }
        long installation = verified(org);
        Set<String> reserved = catalog.slugs(org.id());
        List<String> existing = teams.stream().map(TeamPlan::slug).filter(team -> !team.isBlank()).distinct()
                .filter(team -> reserved.contains(team) || github.findTeam(installation, org.login(), team).isPresent())
                .toList();
        if (!existing.isEmpty()) {
            refusals.put("team_exists",
                    existing.size() == 1 ? "The GitHub team " + existing.getFirst() + " already exists"
                            : "The GitHub teams " + String.join(" and ", existing) + " already exist");
        }
        Map<Long, Repo> available = available(installation, org.login());
        List<Repo> selected = new ArrayList<>();
        for (Long repo : new LinkedHashSet<>(body.repositoryIds())) {
            if (!available.containsKey(repo)) {
                refusals.put("repository_not_in_org", "Choose repositories belonging to this organization");
            }
            else {
                Repo item = available.get(repo);
                selected.add(item);
                catalog.mappings(org.id(), repo)
                        .forEach(name -> warnings.add(item.fullName() + " is mapped in " + name));
            }
        }
        return makePlan(teams, warnings, refusals, selected);
    }

    private static Plan makePlan(List<TeamPlan> teams, List<String> warnings, Map<String, String> refusals,
            List<Repo> repos) {
        return new Plan(new ProjectSetupPreview(teams, List.copyOf(warnings), List.copyOf(refusals.values())), repos,
                refusals.keySet().stream().findFirst().orElse(null));
    }

    private Map<Long, Repo> available(long installation, String login) {
        return github.listRepositories(installation).stream()
                .filter(repo -> repo.fullName().regionMatches(true, 0, login + "/", 0, login.length() + 1))
                .collect(Collectors.toMap(Repo::id, Function.identity(), (left, right) -> left));
    }

    private static TeamPlan teamPlan(Role role, String name, String fallback) {
        String value = name == null || name.isBlank() ? fallback : name.strip();
        return new TeamPlan(role, value, slug(value), role == Role.DEVELOPER ? "push" : "maintain");
    }

    static String slug(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    @Override
    public GitHubResourceView resource(UUID id) {
        var project = project(id);
        var teamViews = catalog.teams(id).stream()
                .map(team -> new TeamView(team.role(), team.name(), team.slug(), team.githubTeamId(),
                        githubWeb.resolve("/orgs/" + project.organizationLogin() + "/teams/" + team.slug())))
                .toList();
        var repos = catalog.repos(id).stream().map(repo -> new RepositoryView(repo.id(), repo.fullName(),
                repo.developersRoleSet() && repo.maintainersRoleSet())).toList();
        return new GitHubResourceView(project.setupState(), teamViews, repos,
                resources.findById(id).map(GitHubResource::reconcile).orElse(true));
    }

    @Override
    @Transactional
    public RepositoryChangePreview replaceRepositories(UUID id, List<Long> ids, boolean preview, int members,
            UUID actor) {
        catalog.lockProject(id);
        var project = project(id);
        var org = catalog.org(project.organizationId());
        var available = available(verified(org), org.login());
        Set<Long> wanted = new LinkedHashSet<>(ids);
        if (wanted.isEmpty() || !available.keySet().containsAll(wanted)) {
            throw DomainProblem.invalid(wanted.isEmpty() ? "no_repositories" : "repository_not_in_org");
        }
        var current = catalog.repos(id);
        Set<Long> existing = current.stream().map(CatalogQueries.RepositoryRow::id).collect(Collectors.toSet());
        var added = wanted.stream().filter(repo -> !existing.contains(repo)).map(available::get).toList();
        var removed = current.stream().filter(repo -> !wanted.contains(repo.id()))
                .map(repo -> new Repo(repo.id(), repo.fullName())).toList();
        if (!preview && (!added.isEmpty() || !removed.isEmpty())) {
            var projectTeams = catalog.teams(id);
            for (Repo repo : removed) {
                repositories.deleteById(new GitHubRepository.Key(id, repo.id()));
                projectTeams.forEach(team -> queueRole(id, org, team, repo, Type.REMOVE_TEAM_REPO));
            }
            for (Repo repo : added) {
                insertRepo(id, repo);
                projectTeams.forEach(team -> queueRole(id, org, team, repo, Type.SET_TEAM_REPO_ROLE));
            }
            audit.append(new AuditLog.Event(actor, null, "REPOSITORIES_CHANGED", org.id(), id, project.name(),
                    current.stream().map(CatalogQueries.RepositoryRow::fullName).sorted().toList().toString(),
                    wanted.stream().map(available::get).map(Repo::fullName).sorted().toList().toString(), null));
        }
        return new RepositoryChangePreview(added.stream().map(Repo::fullName).toList(),
                removed.stream().map(Repo::fullName).toList(), removed.isEmpty() ? 0 : members, !preview);
    }

    private void insertRepo(UUID project, Repo repo) {
        repositories.save(new GitHubRepository(project, repo.id(), repo.fullName()));
    }

    private void queueRole(UUID project, CatalogQueries.Organization org, CatalogQueries.TeamRow team, Repo repo,
            Type type) {
        if (team.githubTeamId() == null) {
            return;
        }
        var target = new Team(team.githubTeamId(), team.slug(), team.role().name());
        var githubOrg = githubOrg(org.id());
        String permission = team.role() == Role.DEVELOPER ? "push" : "maintain";
        Type opposite = type == Type.SET_TEAM_REPO_ROLE ? Type.REMOVE_TEAM_REPO : Type.SET_TEAM_REPO_ROLE;
        github.cancelPending(TaskRequests.repoRole(opposite, project, githubOrg, target, repo, permission).dedupeKey());
        UUID task = github.queue(TaskRequests.repoRole(type, project, githubOrg, target, repo, permission));
        if (type == Type.SET_TEAM_REPO_ROLE) {
            repositories.findById(new GitHubRepository.Key(project, repo.id()))
                    .ifPresent(stored -> stored.roleQueued(team.role(), task));
        }
    }

    @Override
    @Transactional
    public Project setAcceptsRequests(UUID id, boolean accepts, UUID actor) {
        catalog.lockProject(id);
        var project = project(id);
        if (project.acceptsRequests() != accepts) {
            projects.findById(id).orElseThrow(DomainProblem::notFound).acceptRequests(accepts);
            audit.append(new AuditLog.Event(actor, null, "REQUESTS_SWITCHED", project.organizationId(), id,
                    project.name(), Boolean.toString(project.acceptsRequests()), Boolean.toString(accepts), null));
        }
        return project(id);
    }

    @Override
    public Optional<Project> findProject(UUID id) {
        return catalog.findProject(id);
    }

    @Override
    @Transactional
    public ProjectDeletion deleteProject(UUID id, boolean preview, boolean deleteTeams, int people, int requests,
            UUID actor) {
        var initial = project(id);
        catalog.lockOrg(initial.organizationId());
        catalog.lockProject(id);
        var project = project(id);
        var projectTeams = catalog.teams(id);
        var doomed = deleteTeams ? projectTeams.stream().filter(team -> team.githubTeamId() != null).toList()
                : List.<CatalogQueries.TeamRow>of();
        var result = new ProjectDeletion(!preview, people, requests,
                doomed.stream().map(CatalogQueries.TeamRow::slug).toList());
        if (preview) {
            return result;
        }
        var org = githubOrg(project.organizationId());
        // Team setup that has not run yet is dropped; removals of people still need the teams (DD-35).
        for (var team : projectTeams) {
            var target = new Team(team.githubTeamId(), team.slug(), team.role().name());
            github.cancelPending(TaskRequests.createTeam(id, org, target, team.name()).dedupeKey());
            for (var repo : catalog.repos(id)) {
                var item = new Repo(repo.id(), repo.fullName());
                github.cancelPending(
                        TaskRequests.repoRole(Type.SET_TEAM_REPO_ROLE, id, org, target, item, null).dedupeKey());
                github.cancelPending(
                        TaskRequests.repoRole(Type.REMOVE_TEAM_REPO, id, org, target, item, null).dedupeKey());
            }
        }
        // Access Management ends the memberships and queues the removals while the teams are still known.
        events.publishEvent(new OrganizationEvents.ProjectDeleted(id, project.organizationId(), actor));
        doomed.forEach(team -> github.queue(
                TaskRequests.deleteTeam(id, org, new Team(team.githubTeamId(), team.slug(), team.role().name()))));
        removeProjectRows(id);
        audit.append(new AuditLog.Event(actor, null, "PROJECT_DELETED", project.organizationId(), id, project.name(),
                null, null, "people=" + people + " requests=" + requests + " teamsDeleted="
                        + String.join(",", result.teamsToDelete())));
        return result;
    }

    @Override
    @Transactional
    public OrganizationDeletion deleteOrganization(UUID id, boolean preview, int people, UUID actor) {
        catalog.lockOrg(id);
        var org = catalog.org(id);
        var orgProjects = catalog.projects(id).stream().map(Project::id).sorted().toList();
        if (preview) {
            return new OrganizationDeletion(false, orgProjects.size(), people, 0);
        }
        orgProjects.forEach(catalog::lockProject);
        // Subscribers delete their records without queueing GitHub changes; access on GitHub stays as it is.
        events.publishEvent(new OrganizationEvents.OrganizationDeleted(id, org.githubId(), orgProjects, actor));
        int cancelled = github.cancelOpenTasks(org.githubId());
        orgProjects.forEach(this::removeProjectRows);
        exemptions.deleteByOrganization(id);
        orgs.deleteOrganization(id);
        audit.append(new AuditLog.Event(actor, null, "ORG_DELETED", id, null, org.login(), null, null,
                "projects=" + orgProjects.size() + " people=" + people + " cancelledTasks=" + cancelled));
        return new OrganizationDeletion(true, orgProjects.size(), people, cancelled);
    }

    private void removeProjectRows(UUID id) {
        repositories.deleteByProject(id);
        teams.deleteByProject(id);
        resources.deleteByProject(id);
        projects.deleteProject(id);
    }

    @Override
    public Optional<MembershipTarget> target(UUID project, Role role) {
        var data = project(project);
        return catalog.teams(project).stream().filter(team -> team.role() == role && team.githubTeamId() != null)
                .map(team -> new MembershipTarget(githubOrg(data.organizationId()),
                        new Team(team.githubTeamId(), team.slug(), role.name())))
                .findFirst();
    }

    @Override
    public Org githubOrg(UUID id) {
        var org = catalog.org(id);
        return new Org(org.githubId(), org.login(), org.installationId() == null ? 0L : org.installationId());
    }

    @Override
    public boolean isOwner(UUID org, long githubUserId) {
        return ownerReads.isOwner(org, githubUserId);
    }

    @Override
    public List<OrganizationRef> ownedOrgs(long githubUserId) {
        return ownerReads.ownedOrgs(githubUserId);
    }

    @Override
    public List<UUID> orgAdminUsers(UUID org) {
        return ownerReads.adminUsers(org);
    }

    @Override
    public List<UUID> orgAdminUsersOfGitHubOrg(long githubOrgId) {
        return orgs.findByGithubId(githubOrgId).map(org -> ownerReads.adminUsers(org.getId())).orElse(List.of());
    }

    @Override
    public OrgAdmins owners(UUID org) {
        return ownerReads.owners(org);
    }

    @Override
    public OrgAdmins readOwners(UUID org) {
        verified(catalog.org(org));
        ownerReads.read(org);
        return ownerReads.owners(org);
    }

    @Override
    public Expectation expectation(UUID org) {
        return enforcement.expectation(org, githubOrg(org));
    }

    @Override
    public EnforcementMode enforcementMode(UUID org) {
        return enforcement.mode(org);
    }

    @Override
    public void setEnforcementMode(UUID org, EnforcementMode mode, UUID actor) {
        enforcement.setMode(org, mode, actor);
    }

    @Override
    public boolean setReconcile(UUID project, boolean enabled, UUID actor) {
        return enforcement.setReconcile(project, enabled, actor);
    }

    @Override
    public List<Exemption> exemptions(UUID org) {
        return enforcement.exemptions(org);
    }

    @Override
    public Exemption exemption(UUID id) {
        return enforcement.exemption(id);
    }

    @Override
    public Exemption addExemption(UUID org, NewExemption body, UUID actor) {
        return enforcement.add(org, body, actor);
    }

    @Override
    public Exemption changeExemption(UUID id, ExemptionChange body, UUID actor) {
        return enforcement.change(id, body, actor);
    }

    @Override
    public void endExemption(UUID id, UUID actor) {
        enforcement.end(id, actor);
    }

    @Override
    public CleanupMode cleanupMode(UUID org) {
        return enforcement.cleanupMode(org);
    }

    @Override
    public void setCleanupMode(UUID org, CleanupMode mode, UUID actor) {
        enforcement.setCleanupMode(org, mode, actor);
    }

    private static long verified(CatalogQueries.Organization org) {
        if (org.state() != OrganizationState.READY || org.installationId() == null) {
            throw DomainProblem.conflict("installation_not_verified");
        }
        return org.installationId();
    }

    void applyTeamOutcome(Task task) {
        var request = task.request();
        var result = task.result();
        UUID project = request.projectId();
        var payload = request.payload();
        if (result == null) {
            return;
        }
        if (result.outcome() == Outcome.TEAM_CREATED) {
            var role = Role.valueOf(payload.team().role());
            teams.findById(new GitHubTeam.Key(project, role))
                    .ifPresent(team -> team.created(result.githubTeamId(), result.slug()));
            var org = catalog.org(project(project).organizationId());
            var team = new CatalogQueries.TeamRow(role, payload.name(), result.slug(), result.githubTeamId());
            catalog.repos(project).forEach(repo -> queueRole(project, org, team, new Repo(repo.id(), repo.fullName()),
                    Type.SET_TEAM_REPO_ROLE));
            events.publishEvent(new OrganizationEvents.TeamReady(project, role));
        }
        if (result.outcome() == Outcome.ROLE_SET) {
            var role = "DEVELOPER".equals(payload.team().role()) ? Role.DEVELOPER : Role.MAINTAINER;
            repositories.findById(new GitHubRepository.Key(project, payload.repo().id()))
                    .ifPresent(repo -> repo.roleSet(role, task.id()));
        }
    }
}
