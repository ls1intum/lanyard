package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.Maintainer;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/projects/{id}/maintainers")
@Tag(name = "Maintainers")
class MaintainerController {

    private final AccessWorkflow access;

    private final PermissionCheck permissions;

    MaintainerController(AccessWorkflow access, PermissionCheck permissions) {
        this.access = access;
        this.permissions = permissions;
    }

    @GetMapping
    List<Maintainer> listMaintainers(@PathVariable UUID id, @Parameter(hidden = true) @RequestAttribute Caller caller) {
        permissions.requireReview(caller, id);
        return access.maintainers(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Maintainer appointMaintainer(@PathVariable UUID id, @Valid @RequestBody Appointment body,
            @Parameter(hidden = true) @RequestAttribute Caller caller) {
        return access.appoint(id, body.tumId(), body.endsAt(), caller);
    }

    @PutMapping("/{userId}")
    Maintainer renewMaintainer(@PathVariable UUID id, @PathVariable UUID userId, @Valid @RequestBody Renewal body,
            @Parameter(hidden = true) @RequestAttribute Caller caller) {
        return access.renew(id, userId, body.endsAt(), caller);
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMaintainer(@PathVariable UUID id, @PathVariable UUID userId,
            @Parameter(hidden = true) @RequestAttribute Caller caller) {
        access.remove(id, userId, caller);
    }

    record Appointment(@NotBlank @Size(max = 100) String tumId, @NotNull LocalDate endsAt) {
    }

    record Renewal(@NotNull LocalDate endsAt) {
    }
}
