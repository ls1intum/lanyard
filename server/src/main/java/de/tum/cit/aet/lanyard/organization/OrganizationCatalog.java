package de.tum.cit.aet.lanyard.organization;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

/** GitHub organizations, their App installation, and the projects with their repositories and teams. */
public interface OrganizationCatalog {

    enum OrganizationState {
        WAITING_FOR_INSTALLATION, READY, PROBLEM
    }

    enum SetupState {
        BEING_SET_UP, READY
    }

    enum Role {
        DEVELOPER, MAINTAINER
    }

    enum InstallationProblem {
        NOT_INSTALLED, WRONG_ACCOUNT, SUSPENDED, NOT_ALL_REPOSITORIES, MISSING_PERMISSIONS
    }

    record OrganizationSummary(UUID id, String login, OrganizationState state, int projectCount) {
    }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    record InstallationView(URI installUrl, Long installationId, Instant lastCheckAt, InstallationProblem problem,
            List<String> tutorial) {
    }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    record OrganizationDetails(UUID id, String login, OrganizationState state, int projectCount, Long githubOrgId,
            InstallationView installation) {
    }

    record OrgRepository(long githubRepoId, String fullName, List<String> mappedIn) {
    }

    record CreateProject(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 2000) String description,
            @NotEmpty List<@NotNull @Positive Long> repositoryIds, @Size(max = 100) String developersTeamName,
            @Size(max = 100) String maintainersTeamName, @Size(max = 100) String parentTeamSlug,
            Boolean acceptsRequests) {
    }

    record TeamPlan(Role role, String name, String slug, String repositoryRole) {
    }

    record ProjectSetupPreview(List<TeamPlan> teams, List<String> warnings, List<String> refusals) {
    }

    record RepositoryChangePreview(List<String> added, List<String> removed, int peopleLosingAccess, boolean applied) {
    }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    record TeamView(Role role, String name, String slug, Long githubTeamId, URI url) {
    }

    record RepositoryView(long githubRepoId, String fullName, boolean rolesSet) {
    }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    record GitHubResourceView(SetupState setupState, Long parentTeamId, List<TeamView> teams,
            List<RepositoryView> repositories) {
    }

    record Project(UUID id, UUID organizationId, String organizationLogin, String name, String description,
            boolean acceptsRequests, boolean installationVerified, SetupState setupState) {

        public boolean ready() {
            return installationVerified && setupState == SetupState.READY;
        }
    }

    record MembershipTarget(ProvisioningCommands.Org org, ProvisioningCommands.Team team) {
    }

    List<OrganizationSummary> organizations();

    OrganizationDetails organization(UUID id, boolean details);

    OrganizationDetails link(String login, UUID actor);

    OrganizationDetails verify(UUID id, UUID actor);

    List<OrgRepository> repositories(UUID id);

    List<Project> projects(UUID orgId);

    Project project(UUID id);

    void lockProject(UUID id);

    ProjectSetupPreview preview(UUID org, CreateProject body);

    Project create(UUID org, CreateProject body, UUID actor);

    GitHubResourceView resource(UUID project);

    RepositoryChangePreview replaceRepositories(UUID project, List<Long> repos, boolean preview, int members,
            UUID actor);

    Project setAcceptsRequests(UUID project, boolean accepts, UUID actor);

    Optional<MembershipTarget> target(UUID project, Role role);

    ProvisioningCommands.Org githubOrg(UUID org);
}
