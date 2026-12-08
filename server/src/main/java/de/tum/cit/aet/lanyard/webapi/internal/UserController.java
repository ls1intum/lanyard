package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessActions;
import de.tum.cit.aet.lanyard.access.AccessActions.Offboarding;
import de.tum.cit.aet.lanyard.access.AccessActions.Person;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.tags.Tag;

/** People for platform admins: search, offboarding (spec 012, ACC-7) and unlinking GitHub (spec 018). */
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

    /** Removes the person's GitHub link; {@code 409 open_access} until they are offboarded (spec 018). */
    @DeleteMapping("/api/users/{id}/github")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unlinkUserGitHub(@PathVariable UUID id, @AuthenticationPrincipal Caller caller) {
        actions.unlinkGitHub(id, caller);
    }

    @PostMapping("/api/users/{id}/offboard")
    Offboarding offboardUser(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean preview,
            @AuthenticationPrincipal Caller caller) {
        return actions.offboard(id, preview, caller);
    }
}
