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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationEvents;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.SqlTime;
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

    private final JdbcClient sql;

    private final CatalogQueries catalog;

    private final ProvisioningCommands github;

    private final AuditLog audit;

    private final Clock clock;

    private final ApplicationEventPublisher events;

    private final URI githubWeb;

    private final URI installUrl;

    CatalogService(JdbcClient sql, CatalogQueries catalog, ProvisioningCommands github, AuditLog audit, Clock clock,
            ApplicationEventPublisher events, @Value("${lanyard.github.web-url:https://github.com}") URI githubWeb,
            @Value("${lanyard.github.app-slug}") String appSlug) {
        this.sql = sql;
        this.catalog = catalog;
        this.github = github;
        this.audit = audit;
        this.clock = clock;
        this.events = events;
        this.githubWeb = githubWeb;
        if (!appSlug.matches("[a-zA-Z0-9-]{1,100}")) {
            throw new IllegalArgumentException("lanyard.github.app-slug is invalid");
        }
        installUrl = githubWeb.resolve("/apps/" + appSlug + "/installations/new");
    }

    @Override
    public List<OrganizationSummary> organizations() {
        return catalog.orgs().stream()
                .map(org -> new OrganizationSummary(org.id(), org.login(), org.state(), org.projectCount())).toList();
    }

    @Override
    public OrganizationDetails organization(UUID id, boolean details) {
        var org = catalog.org(id);
        return new OrganizationDetails(id, org.login(), org.state(), org.projectCount(),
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
        int inserted = sql.sql("""
                INSERT INTO github_org(id, github_id, login, state) VALUES (?, ?, ?, 'WAITING_FOR_INSTALLATION')
                ON CONFLICT (github_id) DO NOTHING
                """).params(id, resolved.id(), resolved.login()).update();
        if (inserted == 0) {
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
        sql.sql("UPDATE github_org SET installation_id = ?, state = ?, last_check_at = ?, problem = ? WHERE id = ?")
                .params(installationId, state, SqlTime.utc(clock.instant()), problem == null ? null : problem.name(),
                        org.id())
                .update();
        audit.append(new AuditLog.Event(actor, null, problem == null ? "INSTALLATION_VERIFIED" : "INSTALLATION_FAILED",
                org.id(), null, org.login(), org.state().name(), state, problem == null ? null : problem.name()));
    }

    @EventListener
    @org.springframework.core.annotation.Order(0)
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
    public void rename(ProvisioningEvents.GitHubChanged event) {
        if (!"renamed".equals(event.action())) {
            return;
        }
        if ("organization".equals(event.event())) {
            String login = event.body().path("organization").path("login").asString("");
            if (login.matches("[A-Za-z0-9-]{1,39}")) {
                sql.sql("UPDATE github_org SET login = ? WHERE github_id = ?").params(login, event.orgId()).update();
                sql.sql("""
                        UPDATE github_repository r SET full_name = ? || '/' || split_part(r.full_name, '/', 2)
                        FROM project p JOIN github_org o ON o.id = p.organization_id
                        WHERE p.id = r.project_id AND o.github_id = ?
                        """).params(login, event.orgId()).update();
            }
        }
        if ("repository".equals(event.event())) {
            var repo = event.body().path("repository");
            sql.sql("""
                    UPDATE github_repository r SET full_name = ? FROM project p JOIN github_org o ON o.id = p.organization_id
                    WHERE p.id = r.project_id AND o.github_id = ? AND r.github_repo_id = ?
                    """)
                    .params(repo.required("full_name").asString(), event.orgId(), repo.required("id").asLong())
                    .update();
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

    private record Plan(ProjectSetupPreview preview, List<Repo> repositories, Long parent, String errorCode) {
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
        sql.sql("INSERT INTO project(id, organization_id, name, description, accepts_requests) VALUES (?, ?, ?, ?, ?)")
                .params(project, id, body.name().strip(), body.description().strip(),
                        !Boolean.FALSE.equals(body.acceptsRequests()))
                .update();
        sql.sql("INSERT INTO github_resource(project_id, parent_team_id) VALUES (?, ?)").params(project, plan.parent())
                .update();
        for (TeamPlan team : plan.preview().teams()) {
            sql.sql("INSERT INTO github_team(project_id, organization_id, role, name, slug) VALUES (?, ?, ?, ?, ?)")
                    .params(project, id, team.role().name(), team.name(), team.slug()).update();
            github.queue(TaskRequests.createTeam(project, githubOrg(id),
                    new Team(null, team.slug(), team.role().name()), team.name(), plan.parent()));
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
            return makePlan(teams, warnings, refusals, List.of(), null);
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
        for (TeamPlan team : teams) {
            if (!team.slug().isBlank() && (reserved.contains(team.slug())
                    || github.findTeam(installation, org.login(), team.slug()).isPresent())) {
                refusals.put("team_exists", "The GitHub team " + team.slug() + " already exists");
            }
        }
        Long parent = null;
        if (body.parentTeamSlug() != null && !body.parentTeamSlug().isBlank()) {
            parent = github.findTeam(installation, org.login(), body.parentTeamSlug()).map(Team::id).orElse(null);
            if (parent == null) {
                refusals.put("parent_team_not_found", "The parent team was not found");
            }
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
        return makePlan(teams, warnings, refusals, selected, parent);
    }

    private static Plan makePlan(List<TeamPlan> teams, List<String> warnings, Map<String, String> refusals,
            List<Repo> repos, Long parent) {
        return new Plan(new ProjectSetupPreview(teams, List.copyOf(warnings), List.copyOf(refusals.values())), repos,
                parent, refusals.keySet().stream().findFirst().orElse(null));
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
        Long parent = sql.sql("SELECT parent_team_id FROM github_resource WHERE project_id = ?").param(id)
                .query(Long.class).optional().orElse(null);
        var teams = catalog.teams(id).stream()
                .map(team -> new TeamView(team.role(), team.name(), team.slug(), team.githubTeamId(),
                        githubWeb.resolve("/orgs/" + project.organizationLogin() + "/teams/" + team.slug())))
                .toList();
        var repos = catalog.repos(id).stream().map(repo -> new RepositoryView(repo.id(), repo.fullName(),
                repo.developersRoleSet() && repo.maintainersRoleSet())).toList();
        return new GitHubResourceView(project.setupState(), parent, teams, repos);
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
            var teams = catalog.teams(id);
            for (Repo repo : removed) {
                sql.sql("DELETE FROM github_repository WHERE project_id = ? AND github_repo_id = ?")
                        .params(id, repo.id()).update();
                teams.forEach(team -> queueRole(id, org, team, repo, Type.REMOVE_TEAM_REPO));
            }
            for (Repo repo : added) {
                insertRepo(id, repo);
                teams.forEach(team -> queueRole(id, org, team, repo, Type.SET_TEAM_REPO_ROLE));
            }
            audit.append(new AuditLog.Event(actor, null, "REPOSITORIES_CHANGED", org.id(), id, project.name(),
                    current.stream().map(CatalogQueries.RepositoryRow::fullName).sorted().toList().toString(),
                    wanted.stream().map(available::get).map(Repo::fullName).sorted().toList().toString(), null));
        }
        return new RepositoryChangePreview(added.stream().map(Repo::fullName).toList(),
                removed.stream().map(Repo::fullName).toList(), removed.isEmpty() ? 0 : members, !preview);
    }

    private void insertRepo(UUID project, Repo repo) {
        sql.sql("INSERT INTO github_repository(project_id, github_repo_id, full_name) VALUES (?, ?, ?)")
                .params(project, repo.id(), repo.fullName()).update();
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
            String prefix = team.role() == Role.DEVELOPER ? "developers" : "maintainers";
            sql.sql("UPDATE github_repository SET " + prefix
                    + "_role_task_id = ? WHERE project_id = ? AND github_repo_id = ?").params(task, project, repo.id())
                    .update();
        }
    }

    @Override
    @Transactional
    public Project setAcceptsRequests(UUID id, boolean accepts, UUID actor) {
        catalog.lockProject(id);
        var project = project(id);
        if (project.acceptsRequests() != accepts) {
            sql.sql("UPDATE project SET accepts_requests = ? WHERE id = ?").params(accepts, id).update();
            audit.append(new AuditLog.Event(actor, null, "REQUESTS_SWITCHED", project.organizationId(), id,
                    project.name(), Boolean.toString(project.acceptsRequests()), Boolean.toString(accepts), null));
        }
        return project(id);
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
            sql.sql("UPDATE github_team SET github_team_id = ?, slug = ? WHERE project_id = ? AND role = ?")
                    .params(result.githubTeamId(), result.slug(), project, role.name()).update();
            var org = catalog.org(project(project).organizationId());
            var team = new CatalogQueries.TeamRow(role, payload.name(), result.slug(), result.githubTeamId());
            catalog.repos(project).forEach(repo -> queueRole(project, org, team, new Repo(repo.id(), repo.fullName()),
                    Type.SET_TEAM_REPO_ROLE));
            events.publishEvent(new OrganizationEvents.TeamReady(project, role));
        }
        if (result.outcome() == Outcome.ROLE_SET) {
            String prefix = "DEVELOPER".equals(payload.team().role()) ? "developers" : "maintainers";
            sql.sql("UPDATE github_repository SET " + prefix
                    + "_role_set = true WHERE project_id = ? AND github_repo_id = ?" + " AND " + prefix
                    + "_role_task_id = ?").params(project, payload.repo().id(), task.id()).update();
        }
    }
}
