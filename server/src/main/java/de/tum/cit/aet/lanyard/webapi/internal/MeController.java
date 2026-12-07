package de.tum.cit.aet.lanyard.webapi.internal;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.identity.UserDirectory.Account;
import de.tum.cit.aet.lanyard.identity.UserDirectory.LinkedGitHubAccount;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationRef;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping(path = "/api/me", produces = "application/json")
@Tag(name = "Me")
class MeController {

    private final Authentication identity;

    private final UserDirectory users;

    private final AccessWorkflow access;

    private final PermissionCheck permissions;

    private final OrganizationCatalog catalog;

    MeController(Authentication identity, UserDirectory users, AccessWorkflow access, PermissionCheck permissions,
            OrganizationCatalog catalog) {
        this.identity = identity;
        this.users = users;
        this.access = access;
        this.permissions = permissions;
        this.catalog = catalog;
    }

    @GetMapping
    Me getMe(@AuthenticationPrincipal Caller caller) {
        return profile(users.get(caller.userId()), caller);
    }

    @PostMapping("/github/link")
    GitHubLinkStart startGitHubLink(@AuthenticationPrincipal Caller caller, HttpServletResponse response) {
        var redirect = identity.startGitHubLink(caller);
        SessionController.state(response, SessionCookies.LINK, redirect.stateCookie(), Duration.ofMinutes(10));
        return new GitHubLinkStart(redirect.authorizationUrl());
    }

    @PutMapping("/picture-confirmation")
    Me confirmPicture(@AuthenticationPrincipal Caller caller) {
        return profile(users.confirmPicture(caller.userId()), caller);
    }

    private Me profile(Account person, Caller caller) {
        var steps = person.github() == null ? List.of(SetupStep.LINK_GITHUB, SetupStep.CONFIRM_PICTURE)
                : person.pictureConfirmedAt() == null ? List.of(SetupStep.CONFIRM_PICTURE) : List.<SetupStep>of();
        return new Me(person.id(), person.tumId(), person.name(), person.email(), person.github(),
                person.pictureConfirmedAt(),
                new Roles(permissions.canManageOrganization(caller), access.maintainerRoles(person.id()),
                        person.github() == null ? List.of() : catalog.ownedOrgs(Long.parseLong(person.github().id()))),
                steps);
    }

    enum SetupStep {
        LINK_GITHUB, CONFIRM_PICTURE
    }

    record GitHubLinkStart(URI authorizationUrl) {
    }

    record Roles(boolean platformAdmin, List<AccessWorkflow.MaintainerRole> maintainerOf,
            List<OrganizationRef> orgAdminOf) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Me(UUID id, String tumId, String name, String email, LinkedGitHubAccount github, Instant pictureConfirmedAt,
            Roles roles, List<SetupStep> openSteps) {
    }
}
