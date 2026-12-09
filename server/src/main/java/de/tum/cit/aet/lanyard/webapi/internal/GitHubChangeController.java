package de.tum.cit.aet.lanyard.webapi.internal;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.enforcement.GitHubChanges;
import de.tum.cit.aet.lanyard.enforcement.GitHubChanges.Filter;
import de.tum.cit.aet.lanyard.enforcement.GitHubChanges.GitHubChangePage;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The GitHub change log: platform admins see which changes failed or are retrying, and why (REQ-6). */
@RestController
@Tag(name = "Platform")
class GitHubChangeController {

    private final GitHubChanges changes;

    private final PermissionCheck permissions;

    GitHubChangeController(GitHubChanges changes, PermissionCheck permissions) {
        this.changes = changes;
        this.permissions = permissions;
    }

    @GetMapping("/api/platform/github-changes")
    GitHubChangePage listGitHubChanges(@RequestParam(defaultValue = "ATTENTION") Filter filter,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        if (page < 0 || size < 1 || size > 100) {
            throw DomainProblem.invalid("invalid_page");
        }
        return changes.list(filter, page, size);
    }
}
