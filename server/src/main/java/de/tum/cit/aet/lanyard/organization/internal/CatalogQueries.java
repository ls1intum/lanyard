package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationState;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Project;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.SetupState;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Component
class CatalogQueries {

    private final GitHubOrganizationRepository orgs;

    private final CatalogProjectRepository projects;

    private final GitHubTeamRepository teams;

    private final GitHubRepositoryRepository repositories;

    CatalogQueries(GitHubOrganizationRepository orgs, CatalogProjectRepository projects, GitHubTeamRepository teams,
            GitHubRepositoryRepository repositories) {
        this.orgs = orgs;
        this.projects = projects;
        this.teams = teams;
        this.repositories = repositories;
    }

    record Organization(UUID id, long githubId, String login, Long installationId, OrganizationState state,
            Instant checkedAt, InstallationProblem problem, Instant ownersReadAt, long projectCount) {
    }

    /** A project as {@link CatalogProjectRepository#PROJECT} reads it. */
    record ProjectRow(UUID id, UUID organizationId, String login, String name, String description,
            boolean acceptsRequests, OrganizationState state, long createdTeams, long repositoriesWithoutRoles) {

        Project project() {
            boolean ready = createdTeams == 2 && repositoriesWithoutRoles == 0;
            return new Project(id, organizationId, login, name, description, acceptsRequests,
                    state == OrganizationState.READY, ready ? SetupState.READY : SetupState.BEING_SET_UP);
        }
    }

    record TeamRow(Role role, String name, String slug, Long githubTeamId) {
    }

    record RepositoryRow(long id, String fullName, boolean developersRoleSet, boolean maintainersRoleSet) {
    }

    List<Organization> orgs() {
        return orgs.findOrganizations();
    }

    Organization org(UUID id) {
        return orgs.findOrganization(id).orElseThrow(DomainProblem::notFound);
    }

    Optional<Organization> orgByGitHubId(long id) {
        return orgs.findOrganizationByGitHubId(id);
    }

    void lockOrg(UUID id) {
        orgs.findLockedById(id).orElseThrow(DomainProblem::notFound);
    }

    List<Project> projects(UUID org) {
        var rows = org == null ? projects.findProjects() : projects.findProjects(org);
        return rows.stream().map(ProjectRow::project).toList();
    }

    Project project(UUID id) {
        return projects.findProject(id).map(ProjectRow::project).orElseThrow(DomainProblem::notFound);
    }

    Optional<Project> findProject(UUID id) {
        return projects.findProject(id).map(ProjectRow::project);
    }

    void lockProject(UUID id) {
        projects.findLockedById(id).orElseThrow(DomainProblem::notFound);
    }

    List<TeamRow> teams(UUID project) {
        return teams.findByProjectIdOrderByRole(project).stream().map(GitHubTeam::row).toList();
    }

    List<RepositoryRow> repos(UUID project) {
        return repositories.findByProjectIdOrderByFullName(project).stream().map(GitHubRepository::row).toList();
    }

    List<String> mappings(UUID org, long repo) {
        return projects.findNamesMapping(org, repo);
    }

    Set<String> slugs(UUID org) {
        return teams.findSlugs(org);
    }
}
