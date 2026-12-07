package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessActions;
import de.tum.cit.aet.lanyard.access.AccessActions.Candidate;
import de.tum.cit.aet.lanyard.access.AccessActions.DirectGrant;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnMembership;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Direct grants and direct extensions (spec 014, REQ-9), and revocation (spec 013, OVW-3). */
@RestController
@Tag(name = "Grants")
class GrantController {

    private final AccessActions actions;

    GrantController(AccessActions actions) {
        this.actions = actions;
    }

    @GetMapping("/api/projects/{id}/grant-candidates")
    List<Candidate> listGrantCandidates(@PathVariable UUID id, @RequestParam(defaultValue = "") String q,
            @AuthenticationPrincipal Caller caller) {
        return actions.grantCandidates(id, q, caller);
    }

    @GetMapping("/api/projects/{id}/direct-grants")
    List<DirectGrant> listDirectGrants(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        return actions.directGrants(id, caller);
    }

    @PostMapping("/api/projects/{id}/direct-grants")
    @ResponseStatus(HttpStatus.CREATED)
    DirectGrant grantDirectly(@PathVariable UUID id, @Valid @RequestBody NewDirectGrant body,
            @AuthenticationPrincipal Caller caller) {
        return actions.grantDirectly(id, body.userId(), body.duration(), body.endDate(), body.reason(), caller);
    }

    @GetMapping("/api/me/grants")
    List<DirectGrant> listWaitingGrants(@AuthenticationPrincipal Caller caller) {
        return actions.waitingGrants(caller);
    }

    @PostMapping("/api/grants/{id}/acceptance")
    OwnMembership acceptGrant(@PathVariable UUID id, @Valid @RequestBody GrantAcceptance body,
            @AuthenticationPrincipal Caller caller) {
        return actions.acceptGrant(id, body.conductSha256(), caller);
    }

    @PostMapping("/api/grants/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelGrant(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        actions.cancelGrant(id, caller);
    }

    @PostMapping("/api/memberships/{id}/extend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void extendMembership(@PathVariable UUID id, @Valid @RequestBody DirectExtension body,
            @AuthenticationPrincipal Caller caller) {
        actions.extendDirectly(id, body.endDate(), body.reason(), caller);
    }

    @PostMapping("/api/memberships/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokeMembership(@PathVariable UUID id, @RequestBody(required = false) Revocation body,
            @AuthenticationPrincipal Caller caller) {
        actions.revoke(id, body == null ? null : body.comment(), caller);
    }

    /** Exactly one of {@code duration} and {@code endDate}; the reason is required. */
    record NewDirectGrant(@NotNull UUID userId, @Schema(type = "string", example = "P4M") Period duration,
            LocalDate endDate, @NotNull String reason) {
    }

    record GrantAcceptance(@NotNull @Pattern(regexp = "[0-9a-f]{64}") String conductSha256) {
    }

    record DirectExtension(@NotNull LocalDate endDate, @NotNull String reason) {
    }

    record Revocation(String comment) {
    }
}
