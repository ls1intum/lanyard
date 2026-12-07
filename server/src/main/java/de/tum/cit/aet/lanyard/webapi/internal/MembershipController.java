package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberFilter;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberPage;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberSort;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnMembership;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnRequest;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Memberships")
@SecurityScheme(name = MembershipController.PROJECT_MEMBERS_BEARER, type = SecuritySchemeType.HTTP, scheme = "bearer")
class MembershipController {

    static final String PROJECT_MEMBERS_PATH = "/api/projects/{id}/members";

    static final String PROJECT_MEMBERS_BEARER = "projectMembersBearer";

    private final AccessWorkflow access;

    private final PermissionCheck permissions;

    private final OrganizationCatalog catalog;

    MembershipController(AccessWorkflow access, PermissionCheck permissions, OrganizationCatalog catalog) {
        this.access = access;
        this.permissions = permissions;
        this.catalog = catalog;
    }

    @GetMapping("/api/me/memberships")
    List<OwnMembership> listOwnMemberships(@AuthenticationPrincipal Caller caller) {
        return access.ownMemberships(caller);
    }

    /** Asks for more time on an active developer membership (spec 008 US3). */
    @PostMapping("/api/memberships/{id}/extension-requests")
    @ResponseStatus(HttpStatus.CREATED)
    OwnRequest requestExtension(@PathVariable UUID id, @Valid @RequestBody ExtensionRequest body,
            @AuthenticationPrincipal Caller caller) {
        return access.requestExtension(id, body.conductSha256(), body.duration(), body.endDate(), body.justification(),
                caller);
    }

    /** Exactly one of {@code duration} (added to the current end) and {@code endDate}. */
    record ExtensionRequest(@NotNull @Pattern(regexp = "[0-9a-f]{64}") String conductSha256,
            @Schema(type = "string", example = "P1M") Period duration, LocalDate endDate,
            @Schema(maxLength = 1000) String justification) {
    }

    /** The members of a project: its maintainers, the org admins of its org and platform admins (spec 009 FR-001). */
    @GetMapping("/api/projects/{id}/memberships")
    MemberPage listProjectMemberships(@PathVariable UUID id, @RequestParam(required = false) String q,
            @RequestParam(required = false) Role role, @RequestParam(required = false) List<MembershipStatus> status,
            @RequestParam(required = false) LocalDate endsBefore,
            @Parameter(schema = @Schema(allowableValues = { "endsAt", "name",
                    "project" }, defaultValue = "endsAt")) @RequestParam(defaultValue = "endsAt") String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal Caller caller) {
        var project = catalog.project(id);
        permissions.requireReview(caller, id);
        return access.memberships(
                new MemberFilter(q, role, status, project.organizationId(), id, endsBefore, sort(sort), page, size));
    }

    /** The members of every project of an org: its org admins and platform admins (spec 009 FR-002). */
    @GetMapping("/api/organizations/{id}/memberships")
    MemberPage listOrganizationMemberships(@PathVariable UUID id, @RequestParam(required = false) String q,
            @RequestParam(required = false) Role role, @RequestParam(required = false) List<MembershipStatus> status,
            @RequestParam(required = false) UUID project, @RequestParam(required = false) LocalDate endsBefore,
            @Parameter(schema = @Schema(allowableValues = { "endsAt", "name",
                    "project" }, defaultValue = "endsAt")) @RequestParam(defaultValue = "endsAt") String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal Caller caller) {
        catalog.organization(id, false);
        permissions.requireOrgView(caller, id);
        return access.memberships(new MemberFilter(q, role, status, id, project, endsBefore, sort(sort), page, size));
    }

    /** The members of all orgs, for platform admins (spec 009 FR-003). */
    @GetMapping("/api/memberships")
    MemberPage listAllMemberships(@RequestParam(required = false) String q, @RequestParam(required = false) Role role,
            @RequestParam(required = false) List<MembershipStatus> status,
            @RequestParam(required = false) UUID organization, @RequestParam(required = false) UUID project,
            @RequestParam(required = false) LocalDate endsBefore,
            @Parameter(schema = @Schema(allowableValues = { "endsAt", "name",
                    "project" }, defaultValue = "endsAt")) @RequestParam(defaultValue = "endsAt") String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        return access.memberships(
                new MemberFilter(q, role, status, organization, project, endsBefore, sort(sort), page, size));
    }

    /** The sort values of spec 009 FR-005. */
    private static MemberSort sort(String value) {
        return switch (value) {
            case "endsAt" -> MemberSort.END;
            case "name" -> MemberSort.NAME;
            case "project" -> MemberSort.PROJECT;
            default -> throw DomainProblem.invalid("invalid_sort");
        };
    }

    @GetMapping(path = PROJECT_MEMBERS_PATH, produces = "application/json")
    @Operation(summary = "List active project members for external tooling", security = @SecurityRequirement(name = PROJECT_MEMBERS_BEARER))
    ResponseEntity<List<ActiveProjectMember>> listActiveProjectMembers(@PathVariable UUID id) {
        var members = access.activeProjectMembers(id).stream().map(ActiveProjectMember::from).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(members);
    }

    enum ProjectMemberRole {
        @JsonProperty("developer")
        DEVELOPER, @JsonProperty("maintainer")
        MAINTAINER
    }

    record ActiveProjectMember(String tumId, @Schema(types = {
            "string", "null" }) String name, @Schema(types = { "string", "null" }) String email,
            ProjectMemberRole role) {

        static ActiveProjectMember from(AccessWorkflow.ActiveMember member) {
            var role = switch (member.role()) {
                case DEVELOPER -> ProjectMemberRole.DEVELOPER;
                case MAINTAINER -> ProjectMemberRole.MAINTAINER;
            };
            return new ActiveProjectMember(member.tumId(), member.name(), member.email(), role);
        }
    }
}
