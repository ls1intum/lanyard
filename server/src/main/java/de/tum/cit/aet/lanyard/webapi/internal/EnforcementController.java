package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.enforcement.Enforcement;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.CleanupList;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.CleanupModeChange;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.Finding;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.FindingAction;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.FindingKind;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.ModeChange;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.Run;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CleanupMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.EnforcementMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Exemption;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionChange;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.NewExemption;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Access checks (spec 010): org admins act; platform admins read and may start dry runs (FR-016, DD-42).
 */
@RestController
@Tag(name = "Enforcement")
class EnforcementController {

    private final Enforcement enforcement;

    private final OrganizationCatalog catalog;

    private final PermissionCheck permissions;

    EnforcementController(Enforcement enforcement, OrganizationCatalog catalog, PermissionCheck permissions) {
        this.enforcement = enforcement;
        this.catalog = catalog;
        this.permissions = permissions;
    }

    @GetMapping("/api/organizations/{id}/enforcement")
    EnforcementState getEnforcement(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return new EnforcementState(catalog.enforcementMode(id), catalog.cleanupMode(id),
                permissions.isOrgAdmin(caller, id));
    }

    @PutMapping("/api/organizations/{id}/enforcement")
    ModeChange changeEnforcement(@PathVariable UUID id, @Valid @RequestBody ModeSwitch body,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgAdmin(caller, id);
        return enforcement.changeMode(id, body.mode(), Boolean.TRUE.equals(body.preview()), caller.userId());
    }

    @GetMapping("/api/organizations/{id}/reconciliation-runs")
    List<Run> listReconciliationRuns(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return enforcement.runs(id);
    }

    /** A dry run by org admins and platform admins; an enforcing run by org admins only (US1.4, US1.5). */
    @PostMapping("/api/organizations/{id}/reconciliation-runs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Run startReconciliationRun(@PathVariable UUID id, @Valid @RequestBody RunRequest body,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        if (body.dryRun()) {
            permissions.requireOrgView(caller, id);
        }
        else {
            permissions.requireOrgAdmin(caller, id);
        }
        return enforcement.startRun(id, body.dryRun(), caller.userId());
    }

    @GetMapping("/api/reconciliation-runs/{id}")
    Run getReconciliationRun(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        var run = enforcement.run(id);
        permissions.requireOrgView(caller, run.organizationId());
        return run;
    }

    @GetMapping("/api/reconciliation-runs/{id}/findings")
    List<Finding> listFindings(@PathVariable UUID id, @RequestParam(required = false) FindingKind kind,
            @RequestParam(required = false) FindingAction action, @AuthenticationPrincipal Caller caller) {
        var run = enforcement.run(id);
        permissions.requireOrgView(caller, run.organizationId());
        return enforcement.findings(id, kind, action);
    }

    @GetMapping("/api/organizations/{id}/legacy-exemptions")
    List<Exemption> listLegacyExemptions(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return catalog.exemptions(id);
    }

    @PostMapping("/api/organizations/{id}/legacy-exemptions")
    @ResponseStatus(HttpStatus.CREATED)
    Exemption addLegacyExemption(@PathVariable UUID id, @Valid @RequestBody NewExemption body,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgAdmin(caller, id);
        return catalog.addExemption(id, body, caller.userId());
    }

    @PutMapping("/api/legacy-exemptions/{id}")
    Exemption changeLegacyExemption(@PathVariable UUID id, @Valid @RequestBody ExemptionChange body,
            @AuthenticationPrincipal Caller caller) {
        permissions.requireOrgAdmin(caller, catalog.exemption(id).organizationId());
        return catalog.changeExemption(id, body, caller.userId());
    }

    @DeleteMapping("/api/legacy-exemptions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void endLegacyExemption(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        permissions.requireOrgAdmin(caller, catalog.exemption(id).organizationId());
        catalog.endExemption(id, caller.userId());
    }

    @GetMapping("/api/organizations/{id}/cleanup-list")
    CleanupList getCleanupList(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return enforcement.cleanupList(id);
    }

    @PostMapping("/api/organizations/{id}/cleanup-list/removals")
    CleanupRemovals removeFromOrganization(@PathVariable UUID id, @Valid @RequestBody CleanupRemovals body,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgAdmin(caller, id);
        enforcement.removeFromOrg(id, body.githubIds(), caller.userId());
        return body;
    }

    @PutMapping("/api/organizations/{id}/cleanup-mode")
    CleanupModeChange changeCleanupMode(@PathVariable UUID id, @Valid @RequestBody CleanupModeSwitch body,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgAdmin(caller, id);
        return enforcement.changeCleanupMode(id, body.mode(), Boolean.TRUE.equals(body.preview()), caller.userId());
    }

    record CleanupRemovals(@NotNull List<@NotNull Long> githubIds) {
    }

    record CleanupModeSwitch(@NotNull CleanupMode mode, Boolean preview) {
    }

    /** The resource of a project is the project's GitHub resource; its ID is the project ID (PRJ-8). */
    @PutMapping("/api/resources/{id}/reconcile")
    ReconcileState setResourceReconcile(@PathVariable UUID id, @Valid @RequestBody ReconcileState body,
            @AuthenticationPrincipal Caller caller) {
        permissions.requireOrgAdmin(caller, catalog.project(id).organizationId());
        return new ReconcileState(catalog.setReconcile(id, body.enabled(), caller.userId()));
    }

    record EnforcementState(EnforcementMode mode, CleanupMode cleanupMode, boolean orgAdmin) {
    }

    record ModeSwitch(@NotNull EnforcementMode mode, Boolean preview) {
    }

    record RunRequest(boolean dryRun) {
    }

    record ReconcileState(@NotNull Boolean enabled) {
    }
}
