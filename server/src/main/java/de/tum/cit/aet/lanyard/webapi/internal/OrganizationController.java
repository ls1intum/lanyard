package de.tum.cit.aet.lanyard.webapi.internal;

import de.tum.cit.aet.lanyard.access.*;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.*;

@RestController
@Tag(name = "Organizations")
class OrganizationController {
    private final OrganizationCatalog catalog;
    private final PermissionCheck permissions;
    private final ProjectController projects;

    OrganizationController(OrganizationCatalog catalog, PermissionCheck permissions, ProjectController projects) {
        this.catalog = catalog;
        this.permissions = permissions;
        this.projects = projects;
    }

    @GetMapping("/api/organizations")
    List<OrganizationSummary> listOrganizations() { return catalog.organizations(); }

    @GetMapping("/api/organizations/{id}")
    OrganizationDetails getOrganization(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestAttribute(required = false) Caller caller) {
        return catalog.organization(id, permissions.canManageOrganization(caller));
    }

    @PostMapping("/api/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    OrganizationDetails linkOrganization(@Valid @RequestBody LinkOrganization body,
            @Parameter(hidden = true) @RequestAttribute Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.link(body.login(), caller.userId());
    }

    @PostMapping("/api/organizations/{id}/verification")
    OrganizationDetails verifyInstallation(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestAttribute Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.verify(id, caller.userId());
    }

    @GetMapping("/api/organizations/{id}/repositories")
    List<OrgRepository> listOrganizationRepositories(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestAttribute Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return catalog.repositories(id);
    }

    @GetMapping("/api/organizations/{id}/projects")
    List<ProjectController.ProjectSummary> listOrganizationProjects(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestAttribute(required = false) Caller caller) {
        catalog.organization(id, false);
        return catalog.projects(id).stream().map(project -> projects.summary(project, caller)).toList();
    }

    @GetMapping("/github/installed")
    ResponseEntity<Void> installed(@RequestParam(name = "installation_id", required = false) Long id) {
        if (id != null) {
            try {
                catalog.installed(id);
            } catch (DomainProblem ignored) {
                // The webhook and the platform admin can verify again if GitHub is unavailable.
            }
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/installed")).build();
    }

    record LinkOrganization(@NotBlank String login) {}
}
