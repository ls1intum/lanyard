package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationState;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Project;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.SetupState;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.SqlTime;

@Component
class CatalogQueries {

    private final JdbcClient sql;

    CatalogQueries(JdbcClient sql) {
        this.sql = sql;
    }

    record Organization(UUID id, long githubId, String login, Long installationId, OrganizationState state,
            Instant checkedAt, InstallationProblem problem, int projectCount) {
    }

    record TeamRow(Role role, String name, String slug, Long githubTeamId) {
    }

    record RepositoryRow(long id, String fullName, boolean developersRoleSet, boolean maintainersRoleSet) {
    }

    private static final String ORGS = """
            SELECT o.*, (SELECT count(*) FROM project p WHERE p.organization_id = o.id) AS project_count
            FROM github_org o
            """;

    private static final String PROJECTS = """
            SELECT p.*, o.login, o.state = 'READY' AS installation_verified,
                ((SELECT count(*) FROM github_team t WHERE t.project_id = p.id AND t.github_team_id IS NOT NULL) = 2
                AND NOT EXISTS (SELECT 1 FROM github_repository r WHERE r.project_id = p.id
                    AND NOT (r.developers_role_set AND r.maintainers_role_set))) AS team_setup_ready
            FROM project p JOIN github_org o ON o.id = p.organization_id
            """;

    List<Organization> orgs() {
        return sql.sql(ORGS + " ORDER BY lower(o.login)").query(CatalogQueries::mapOrg).list();
    }

    Organization org(UUID id) {
        return sql.sql(ORGS + " WHERE o.id = ?").param(id).query(CatalogQueries::mapOrg).optional()
                .orElseThrow(DomainProblem::notFound);
    }

    Optional<Organization> orgByGitHubId(long id) {
        return sql.sql(ORGS + " WHERE o.github_id = ?").param(id).query(CatalogQueries::mapOrg).optional();
    }

    void lockOrg(UUID id) {
        sql.sql("SELECT id FROM github_org WHERE id = ? FOR UPDATE").param(id).query(UUID.class).optional()
                .orElseThrow(DomainProblem::notFound);
    }

    List<Project> projects(UUID org) {
        return sql.sql(PROJECTS + " WHERE (?::uuid IS NULL OR p.organization_id = ?) ORDER BY lower(p.name), p.id")
                .params(org, org).query(CatalogQueries::mapProject).list();
    }

    Project project(UUID id) {
        return sql.sql(PROJECTS + " WHERE p.id = ?").param(id).query(CatalogQueries::mapProject).optional()
                .orElseThrow(DomainProblem::notFound);
    }

    void lockProject(UUID id) {
        sql.sql("SELECT id FROM project WHERE id = ? FOR UPDATE").param(id).query(UUID.class).optional()
                .orElseThrow(DomainProblem::notFound);
    }

    List<TeamRow> teams(UUID project) {
        return sql.sql("SELECT role, name, slug, github_team_id FROM github_team WHERE project_id = ? ORDER BY role")
                .param(project).query(TeamRow.class).list();
    }

    List<RepositoryRow> repos(UUID project) {
        return sql.sql("""
                SELECT github_repo_id AS id, full_name, developers_role_set, maintainers_role_set
                FROM github_repository WHERE project_id = ? ORDER BY full_name
                """).param(project).query(RepositoryRow.class).list();
    }

    List<String> mappings(UUID org, long repo) {
        return sql.sql("""
                SELECT p.name FROM github_repository r JOIN project p ON p.id = r.project_id
                WHERE p.organization_id = ? AND r.github_repo_id = ? ORDER BY p.name
                """).params(org, repo).query(String.class).list();
    }

    Set<String> slugs(UUID org) {
        return sql.sql("SELECT slug FROM github_team WHERE organization_id = ?").param(org).query(String.class).set();
    }

    private static Organization mapOrg(ResultSet row, int index) throws SQLException {
        String problem = row.getString("problem");
        return new Organization(row.getObject("id", UUID.class), row.getLong("github_id"), row.getString("login"),
                row.getObject("installation_id", Long.class), OrganizationState.valueOf(row.getString("state")),
                SqlTime.instant(row, "last_check_at"), problem == null ? null : InstallationProblem.valueOf(problem),
                row.getInt("project_count"));
    }

    private static Project mapProject(ResultSet row, int index) throws SQLException {
        return new Project(row.getObject("id", UUID.class), row.getObject("organization_id", UUID.class),
                row.getString("login"), row.getString("name"), row.getString("description"),
                row.getBoolean("accepts_requests"), row.getBoolean("installation_verified"),
                row.getBoolean("team_setup_ready") ? SetupState.READY : SetupState.BEING_SET_UP);
    }
}
