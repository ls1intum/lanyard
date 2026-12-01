package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnMembership;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.Operation;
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

    MembershipController(AccessWorkflow access) {
        this.access = access;
    }

    @GetMapping("/api/me/memberships")
    List<OwnMembership> listOwnMemberships(@AuthenticationPrincipal Caller caller) {
        return access.ownMemberships(caller);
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
