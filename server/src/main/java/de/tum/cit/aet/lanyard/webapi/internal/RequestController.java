package de.tum.cit.aet.lanyard.webapi.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnRequest;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ReviewItem;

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
import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Requests")
class RequestController {

    private final AccessWorkflow access;

    private final AccessActions actions;

    RequestController(AccessWorkflow access, AccessActions actions) {
        this.access = access;
        this.actions = actions;
    }

    @PostMapping("/api/projects/{id}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    OwnRequest requestAccess(@PathVariable UUID id, @Valid @RequestBody NewRequest body,
            @AuthenticationPrincipal Caller caller) {
        return access.request(id, body.conductSha256(), body.duration(), body.endDate(), body.justification(), caller);
    }

    @GetMapping("/api/projects/{id}/requests")
    ReviewPage listProjectRequests(@PathVariable UUID id, @RequestParam(defaultValue = "PENDING") RequestStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Caller caller) {
        if (page < 0 || size < 1 || size > 100) {
            throw DomainProblem.invalid("invalid_page");
        }
        var items = access.review(id, status, caller);
        int start = (int) Math.min(items.size(), (long) page * size);
        return new ReviewPage(items.subList(start, Math.min(items.size(), start + size)), items.size());
    }

    @GetMapping("/api/me/requests")
    List<OwnRequest> listOwnRequests(@AuthenticationPrincipal Caller caller) {
        return access.ownRequests(caller);
    }

    @GetMapping("/api/requests/{id}")
    OwnRequest getOwnRequest(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        return access.ownRequest(id, caller);
    }

    @PostMapping("/api/requests/{id}/approve")
    ReviewItem approveRequest(@PathVariable UUID id, @Valid @NotNull @RequestBody Approval body,
            @AuthenticationPrincipal Caller caller) {
        return access.approve(id, body.pictureConfirmed(), body.endDate(), caller);
    }

    @PostMapping("/api/requests/{id}/withdraw")
    OwnRequest withdrawRequest(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        return actions.withdraw(id, caller);
    }

    @PostMapping("/api/requests/{id}/reject")
    ReviewItem rejectRequest(@PathVariable UUID id, @Valid @NotNull @RequestBody Rejection body,
            @AuthenticationPrincipal Caller caller) {
        return access.reject(id, body.comment(), caller);
    }

    /** Exactly one of {@code duration} (a preset such as {@code P4M}) and {@code endDate} (spec 008 FR-002). */
    record NewRequest(@NotNull @Pattern(regexp = "[0-9a-f]{64}") String conductSha256,
            @Schema(type = "string", example = "P4M") Period duration, LocalDate endDate,
            @Schema(maxLength = 1000) String justification) {
    }

    /** {@code endDate}, if given, replaces the requested period (spec 008 FR-006). */
    record Approval(boolean pictureConfirmed, LocalDate endDate) {
    }

    record Rejection(String comment) {
    }

    record ReviewPage(List<ReviewItem> items, int total) {
    }
}
