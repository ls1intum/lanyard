package de.tum.cit.aet.lanyard.webapi.internal;

import de.tum.cit.aet.lanyard.access.*;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.Maintainer;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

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

    record Appointment(@NotBlank @Size(max = 100) String tumId, @NotNull LocalDate endsAt) {}
    record Renewal(@NotNull LocalDate endsAt) {}
}
