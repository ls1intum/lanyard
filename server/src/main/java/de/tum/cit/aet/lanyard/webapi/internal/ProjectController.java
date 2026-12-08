package de.tum.cit.aet.lanyard.webapi.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CreateProject;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.GitHubResourceView;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Project;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ProjectDeletion;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ProjectSetupPreview;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.RepositoryChangePreview;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.SetupState;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OpenState;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Projects")
class ProjectController {

    private final OrganizationCatalog catalog;

    private final AccessWorkflow access;

    private final PermissionCheck permissions;

    ProjectController(OrganizationCatalog catalog, AccessWorkflow access, PermissionCheck permissions) {
        this.catalog = catalog;
        this.access = access;
        this.permissions = permissions;
    }

    @GetMapping("/api/projects")
    List<ProjectSummary> listProjects(@AuthenticationPrincipal Caller caller) {
        return catalog.projects(null).stream().map(project -> summary(project, caller)).toList();
    }

    @GetMapping("/api/projects/{id}")
    ProjectDetails getProject(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        return details(catalog.project(id), caller);
    }

    @PostMapping("/api/organizations/{id}/projects")
    @ApiResponse(responseCode = "200", description = "Project setup preview", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProjectSetupPreview.class)))
    @ApiResponse(responseCode = "201", description = "Project created", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProjectDetails.class)))
    ResponseEntity<?> createProject(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean preview,
            @Valid @RequestBody CreateProject body, @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        if (preview) {
            return ResponseEntity.ok(catalog.preview(id, body));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(details(catalog.create(id, body, caller.userId()), caller));
    }

    @PutMapping("/api/projects/{id}/repositories")
    RepositoryChangePreview replaceProjectRepositories(@PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean preview, @Valid @RequestBody Repositories body,
            @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.replaceRepositories(id, body.repositoryIds(), preview, access.memberCount(id), caller.userId());
    }

    /** Ends all access in the project and deletes it (PRJ-9, DD-35); {@code preview} only reports the effects. */
    @DeleteMapping("/api/projects/{id}")
    ProjectDeletion deleteProject(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean preview,
            @RequestParam(defaultValue = "false") boolean deleteTeams, @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        catalog.project(id);
        return catalog.deleteProject(id, preview, deleteTeams, access.memberCount(id), access.openRequestCount(id),
                caller.userId());
    }

    @GetMapping("/api/projects/{id}/resources")
    GitHubResourceView getProjectResources(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        permissions.requireReview(caller, id);
        return catalog.resource(id);
    }

    @PutMapping("/api/projects/{id}/accepts-requests")
    ProjectDetails setAcceptsRequests(@PathVariable UUID id, @Valid @RequestBody RequestsSwitch body,
            @AuthenticationPrincipal Caller caller) {
        permissions.requireMaintainer(caller, id);
        return details(catalog.setAcceptsRequests(id, body.acceptsRequests(), caller.userId()), caller);
    }

    ProjectSummary summary(Project project, Caller caller) {
        return new ProjectSummary(project.id(), project.name(), project.description(), project.organizationId(),
                project.organizationLogin(), access.maintainerNames(project.id()), open(project, caller));
    }

    private ProjectDetails details(Project project, Caller caller) {
        return new ProjectDetails(project.id(), project.name(), project.description(), project.organizationId(),
                project.organizationLogin(), access.maintainerNames(project.id()), open(project, caller),
                project.acceptsRequests(), project.setupState());
    }

    private OpenState open(Project project, Caller caller) {
        return access.openState(project.id(), permissions.canSeeProjectDetails(caller, project.id()));
    }

    record ProjectSummary(UUID id, String name, String description, UUID organizationId, String organizationLogin,
            List<String> maintainerNames, OpenState openForRequests) {
    }

    record ProjectDetails(UUID id, String name, String description, UUID organizationId, String organizationLogin,
            List<String> maintainerNames, OpenState openForRequests, boolean acceptsRequests, SetupState setupState) {
    }

    record Repositories(@NotEmpty List<@NotNull @Positive Long> repositoryIds) {
    }

    record RequestsSwitch(@NotNull Boolean acceptsRequests) {
    }
}
