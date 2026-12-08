package de.tum.cit.aet.lanyard.webapi.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrgRepository;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationDeletion;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationDetails;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationSummary;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Organizations")
class OrganizationController {

    private final OrganizationCatalog catalog;

    private final PermissionCheck permissions;

    private final ProjectController projects;

    private final AccessWorkflow access;

    OrganizationController(OrganizationCatalog catalog, PermissionCheck permissions, ProjectController projects,
            AccessWorkflow access) {
        this.catalog = catalog;
        this.permissions = permissions;
        this.projects = projects;
        this.access = access;
    }

    @GetMapping("/api/organizations")
    List<OrganizationSummary> listOrganizations() {
        return catalog.organizations();
    }

    @GetMapping("/api/organizations/{id}")
    OrganizationDetails getOrganization(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        return catalog.organization(id, permissions.canManageOrganization(caller));
    }

    @PostMapping("/api/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    OrganizationDetails linkOrganization(@Valid @RequestBody LinkOrganization body,
            @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.link(body.login(), caller.userId());
    }

    @PostMapping("/api/organizations/{id}/verification")
    OrganizationDetails verifyInstallation(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.verify(id, caller.userId());
    }

    /**
     * Removes the org and its projects from Lanyard (spec 017). Nothing changes on GitHub; {@code preview} only reports
     * the counts.
     */
    @DeleteMapping("/api/organizations/{id}")
    OrganizationDeletion deleteOrganization(@PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean preview, @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        catalog.organization(id, false);
        return catalog.deleteOrganization(id, preview, access.organizationMemberCount(id), caller.userId());
    }

    @GetMapping("/api/organizations/{id}/repositories")
    List<OrgRepository> listOrganizationRepositories(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.repositories(id);
    }

    @GetMapping("/api/organizations/{id}/projects")
    List<ProjectController.ProjectSummary> listOrganizationProjects(@PathVariable UUID id,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        return catalog.projects(id).stream().map(project -> projects.summary(project, caller)).toList();
    }

    @GetMapping("/api/organizations/{id}/admins")
    OrganizationCatalog.OrgAdmins listOrganizationAdmins(@PathVariable UUID id,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return catalog.owners(id);
    }

    @PostMapping("/api/organizations/{id}/admins/refresh")
    OrganizationCatalog.OrgAdmins refreshOrganizationAdmins(@PathVariable UUID id,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return catalog.readOwners(id);
    }

    @GetMapping("/github/installed")
    ResponseEntity<Void> installed() {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/installed"))
                .header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }

    record LinkOrganization(@NotBlank String login) {
    }
}
