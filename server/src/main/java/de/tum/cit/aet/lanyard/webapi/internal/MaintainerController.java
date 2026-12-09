package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.Maintainer;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MaintainerCandidates;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrgAdmin;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/projects/{id}")
@Tag(name = "Maintainers")
class MaintainerController {

    private final AccessWorkflow access;

    private final PermissionCheck permissions;

    private final OrganizationCatalog catalog;

    MaintainerController(AccessWorkflow access, PermissionCheck permissions, OrganizationCatalog catalog) {
        this.access = access;
        this.permissions = permissions;
        this.catalog = catalog;
    }

    /** The appointed maintainers, and the org admins of the project's org, who decide like maintainers (spec 007). */
    @GetMapping("/maintainers")
    MaintainerList listMaintainers(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        permissions.requireReview(caller, id);
        var admins = catalog.owners(catalog.project(id).organizationId());
        return new MaintainerList(access.maintainers(id), admins.current() ? admins.owners() : List.of());
    }

    record MaintainerList(List<Maintainer> maintainers, List<OrgAdmin> orgAdmins) {
    }

    /**
     * People to appoint, by TUM ID, name or email: Lanyard's users and the TUM directory (spec 019). Shorter queries
     * than
     * two characters find nobody.
     */
    @GetMapping("/maintainer-candidates")
    MaintainerCandidates listMaintainerCandidates(@PathVariable UUID id, @RequestParam(defaultValue = "") String q,
            @AuthenticationPrincipal Caller caller) {
        return access.maintainerCandidates(id, q, caller);
    }

    @PostMapping("/maintainers")
    @ResponseStatus(HttpStatus.CREATED)
    Maintainer appointMaintainer(@PathVariable UUID id, @Valid @RequestBody Appointment body,
            @AuthenticationPrincipal Caller caller) {
        return access.appoint(id, body.tumId(), body.endsAt(), caller);
    }

    @PutMapping("/maintainers/{userId}")
    Maintainer renewMaintainer(@PathVariable UUID id, @PathVariable UUID userId, @Valid @RequestBody Renewal body,
            @AuthenticationPrincipal Caller caller) {
        return access.renew(id, userId, body.endsAt(), caller);
    }

    @DeleteMapping("/maintainers/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMaintainer(@PathVariable UUID id, @PathVariable UUID userId, @AuthenticationPrincipal Caller caller) {
        access.remove(id, userId, caller);
    }

    record Appointment(@NotBlank @Size(max = 100) String tumId, @NotNull LocalDate endsAt) {
    }

    record Renewal(@NotNull LocalDate endsAt) {
    }
}
