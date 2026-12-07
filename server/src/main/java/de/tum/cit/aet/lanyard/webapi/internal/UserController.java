package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessActions;
import de.tum.cit.aet.lanyard.access.AccessActions.Offboarding;
import de.tum.cit.aet.lanyard.access.AccessActions.Person;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.tags.Tag;

/** People for platform admins: search and offboarding (spec 012, ACC-7). */
@RestController
@Tag(name = "Users")
class UserController {

    private final AccessActions actions;

    UserController(AccessActions actions) {
        this.actions = actions;
    }

    @GetMapping("/api/users")
    List<Person> searchUsers(@RequestParam(defaultValue = "") String q, @AuthenticationPrincipal Caller caller) {
        return actions.people(q, caller);
    }

    @PostMapping("/api/users/{id}/offboard")
    Offboarding offboardUser(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean preview,
            @AuthenticationPrincipal Caller caller) {
        return actions.offboard(id, preview, caller);
    }
}
