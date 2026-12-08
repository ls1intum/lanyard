package de.tum.cit.aet.lanyard.organization;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonInclude;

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

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record InstallationView(URI installUrl, Long installationId, Instant lastCheckAt, InstallationProblem problem,
            List<String> tutorial) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OrganizationDetails(UUID id, String login, OrganizationState state, int projectCount, Long githubOrgId,
            InstallationView installation) {
    }

    record OrgRepository(long githubRepoId, String fullName, List<String> mappedIn) {
    }

    record CreateProject(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 2000) String description,
            @NotEmpty List<@NotNull @Positive Long> repositoryIds, @Size(max = 100) String developersTeamName,
            @Size(max = 100) String maintainersTeamName, Boolean acceptsRequests) {
    }

    record TeamPlan(Role role, String name, String slug, String repositoryRole) {
    }

    record ProjectSetupPreview(List<TeamPlan> teams, List<String> warnings, List<String> refusals) {
    }

    record RepositoryChangePreview(List<String> added, List<String> removed, int peopleLosingAccess, boolean applied) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TeamView(Role role, String name, String slug, Long githubTeamId, URI url) {
    }

    record RepositoryView(long githubRepoId, String fullName, boolean rolesSet) {
    }

    /** {@code reconcile}: whether access checks correct the project's teams (spec 010, PRJ-8). */
    record GitHubResourceView(SetupState setupState, List<TeamView> teams, List<RepositoryView> repositories,
            boolean reconcile) {
    }

    record Project(UUID id, UUID organizationId, String organizationLogin, String name, String description,
            boolean acceptsRequests, boolean installationVerified, SetupState setupState) {

        public boolean ready() {
            return installationVerified && setupState == SetupState.READY;
        }
    }

    record OrganizationRef(UUID id, String login) {
    }

    /**
     * The effects of deleting a project (PRJ-9, DD-35): {@code peopleLosingAccess} people with a pending or active
     * membership, and the GitHub teams that are deleted too when asked.
     */
    record ProjectDeletion(boolean applied, int peopleLosingAccess, int openRequests, List<String> teamsToDelete) {
    }

    /** The effects of removing an org from Lanyard (spec 017); nothing changes on GitHub. */
    record OrganizationDeletion(boolean applied, int projects, int peopleWithAccess, int cancelledTasks) {
    }

    /** An owner of the org on GitHub, with the Lanyard user linked to that GitHub account, if any. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OrgAdmin(long githubId, String login, URI avatarUrl, UUID userId, String name, String tumId) {
    }

    /**
     * The stored owners of an org and the time of the last successful read; {@code current} is false while the list
     * grants no rights (org not ready or not read for 24 hours).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OrgAdmins(List<OrgAdmin> owners, Instant readAt, boolean current) {
    }

    /** Every org starts in dry run; only its org admins switch enforcement on (spec 010 FR-001, FR-002). */
    enum EnforcementMode {
        DRY_RUN, ENFORCING
    }

    /** What happens to org membership when a person's last membership in the org ends (spec 011, ORG-8). */
    enum CleanupMode {
        AUTOMATIC, MANUAL
    }

    enum ExemptionSubject {
        TEAM, USER
    }

    /** A project team; {@code githubTeamId} is null while its {@code CREATE_TEAM} task is pending. */
    record KnownTeam(UUID projectId, String projectName, Role role, Long githubTeamId, String slug, boolean reconcile) {
    }

    record MappedRepository(UUID projectId, long githubRepoId, String fullName) {
    }

    /** What enforcement expects in an org: the project teams and the repositories mapped to projects (FR-005, 006). */
    record Expectation(UUID organizationId, ProvisioningCommands.Org org, EnforcementMode mode, List<KnownTeam> teams,
            List<MappedRepository> repositories) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Exemption(UUID id, UUID organizationId, ExemptionSubject subjectType, long githubId, String name,
            LocalDate endsOn, Instant endsAt, String reason, UUID createdBy, Instant createdAt, Instant endedAt,
            boolean active, boolean endingSoon) {
    }

    record NewExemption(@NotNull ExemptionSubject subjectType, @Positive long githubId,
            @NotBlank @Size(max = 100) String name, @NotNull LocalDate endsOn,
            @NotBlank @Size(max = 500) String reason) {
    }

    record ExemptionChange(@NotNull LocalDate endsOn, @Size(max = 500) String reason) {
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

    /** The project, or empty when it was deleted. */
    Optional<Project> findProject(UUID id);

    void lockProject(UUID id);

    ProjectSetupPreview preview(UUID org, CreateProject body);

    Project create(UUID org, CreateProject body, UUID actor);

    GitHubResourceView resource(UUID project);

    RepositoryChangePreview replaceRepositories(UUID project, List<Long> repos, boolean preview, int members,
            UUID actor);

    Project setAcceptsRequests(UUID project, boolean accepts, UUID actor);

    /**
     * Deletes a project after ending its access (PRJ-9, DD-35). {@code people} and {@code requests} are the counts the
     * preview reports; {@code deleteTeams} also queues the deletion of both GitHub teams.
     */
    ProjectDeletion deleteProject(UUID project, boolean preview, boolean deleteTeams, int people, int requests,
            UUID actor);

    /**
     * Removes an org and its projects from Lanyard without changing anything on GitHub (spec 017): access, teams and
     * repository roles stay, and open GitHub changes of the org are cancelled.
     */
    OrganizationDeletion deleteOrganization(UUID org, boolean preview, int people, UUID actor);

    Optional<MembershipTarget> target(UUID project, Role role);

    ProvisioningCommands.Org githubOrg(UUID org);

    /** Whether this GitHub user is an owner of the org according to a current owner list (spec 007 FR-004). */
    boolean isOwner(UUID org, long githubUserId);

    List<OrganizationRef> ownedOrgs(long githubUserId);

    /** The Lanyard users who are org admins of the org now. */
    List<UUID> orgAdminUsers(UUID org);

    /** The org admins of the org with this GitHub ID; none when Lanyard does not manage that org. */
    List<UUID> orgAdminUsersOfGitHubOrg(long githubOrgId);

    OrgAdmins owners(UUID org);

    /** Reads the owners from GitHub now and returns the stored result. */
    OrgAdmins readOwners(UUID org);

    Expectation expectation(UUID org);

    EnforcementMode enforcementMode(UUID org);

    void setEnforcementMode(UUID org, EnforcementMode mode, UUID actor);

    /** Switches enforcement for the project's teams on or off (PRJ-8); returns the new value. */
    boolean setReconcile(UUID project, boolean enabled, UUID actor);

    List<Exemption> exemptions(UUID org);

    Exemption exemption(UUID id);

    Exemption addExemption(UUID org, NewExemption body, UUID actor);

    Exemption changeExemption(UUID id, ExemptionChange body, UUID actor);

    void endExemption(UUID id, UUID actor);

    CleanupMode cleanupMode(UUID org);

    void setCleanupMode(UUID org, CleanupMode mode, UUID actor);
}
