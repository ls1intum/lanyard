package de.tum.cit.aet.lanyard.webapi.internal;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.*;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory.*;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/me", produces = "application/json")
@Tag(name = "Me")
class MeController {
    private final Authentication identity;
    private final UserDirectory users;
    private final AccessWorkflow access;
    private final PermissionCheck permissions;

    MeController(Authentication identity, UserDirectory users, AccessWorkflow access, PermissionCheck permissions) {
        this.identity = identity;
        this.users = users;
        this.access = access;
        this.permissions = permissions;
    }

    @GetMapping
    Me getMe(@Parameter(hidden = true) @RequestAttribute Caller caller) {
        return profile(users.get(caller.userId()), caller);
    }

    @PostMapping("/github/link")
    GitHubLinkStart startGitHubLink(@Parameter(hidden = true) @RequestAttribute Caller caller, HttpServletResponse response) {
        var redirect = identity.startGitHubLink(caller);
        SessionController.state(response, SessionCookies.LINK, redirect.stateCookie(), "/github/callback", Duration.ofMinutes(10));
        return new GitHubLinkStart(redirect.authorizationUrl());
    }

    @PutMapping("/picture-confirmation")
    Me confirmPicture(@Parameter(hidden = true) @RequestAttribute Caller caller) {
        return profile(users.confirmPicture(caller.userId()), caller);
    }

    private Me profile(Account person, Caller caller) {
        var steps = person.github() == null ? List.of(SetupStep.LINK_GITHUB, SetupStep.CONFIRM_PICTURE)
                : person.pictureConfirmedAt() == null ? List.of(SetupStep.CONFIRM_PICTURE) : List.<SetupStep>of();
        return new Me(person.id(), person.tumId(), person.name(), person.email(), person.github(),
                person.pictureConfirmedAt(), new Roles(permissions.canManageOrganization(caller),
                access.maintainerRoles(person.id()), List.of()), steps);
    }

    enum SetupStep { LINK_GITHUB, CONFIRM_PICTURE }
    record GitHubLinkStart(URI authorizationUrl) {}
    record Roles(boolean platformAdmin, List<AccessWorkflow.MaintainerRole> maintainerOf, List<UUID> orgAdminOf) {}
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    record Me(UUID id, String tumId, String name, String email, LinkedGitHubAccount github,
              Instant pictureConfirmedAt, Roles roles, List<SetupStep> openSteps) {}
}
