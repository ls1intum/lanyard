package de.tum.cit.aet.lanyard.access.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Service
class PermissionService implements PermissionCheck {

    private final MembershipStore memberships;

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final Clock clock;

    private final byte[] projectMembersSecret;

    PermissionService(MembershipStore memberships, UserDirectory users, OrganizationCatalog catalog, Clock clock,
            @Value("${project-members-api-secret:}") String projectMembersSecret) {
        this.memberships = memberships;
        this.users = users;
        this.catalog = catalog;
        this.clock = clock;
        this.projectMembersSecret = projectMembersSecret.isBlank() ? new byte[0]
                : projectMembersSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void requirePlatformAdmin(Caller caller) {
        if (!canManageOrganization(caller)) {
            throw DomainProblem.forbidden();
        }
    }

    @Override
    public void requireMaintainer(Caller caller, UUID project) {
        if (!maintains(caller, project)) {
            throw DomainProblem.forbidden();
        }
    }

    @Override
    public void requireReview(Caller caller, UUID project) {
        if (!canSeeProjectDetails(caller, project)) {
            throw DomainProblem.forbidden();
        }
    }

    @Override
    public void requireDecision(Caller caller, UUID project, UUID requester) {
        if (caller != null && caller.userId().equals(requester)) {
            throw new DomainProblem(403, "own_request");
        }
        requireMaintainer(caller, project);
    }

    @Override
    public boolean canSeeProjectDetails(Caller caller, UUID project) {
        return canManageOrganization(caller) || maintains(caller, project);
    }

    @Override
    public boolean canManageOrganization(Caller caller) {
        return caller != null && caller.platformAdmin();
    }

    @Override
    public boolean canListActiveProjectMembers(String bearerToken) {
        return bearerToken != null && projectMembersSecret.length > 0
                && MessageDigest.isEqual(projectMembersSecret, bearerToken.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void requireAppointment(Caller caller, UUID project) {
        if (!canManageOrganization(caller) && !isOrgAdmin(caller, catalog.project(project).organizationId())) {
            throw DomainProblem.forbidden();
        }
    }

    /** Resolved from the caller's linked GitHub account on every call; nothing is cached (spec 007 FR-007). */
    @Override
    public boolean isOrgAdmin(Caller caller, UUID organization) {
        if (caller == null) {
            return false;
        }
        var github = users.get(caller.userId()).github();
        return github != null && catalog.isOwner(organization, Long.parseLong(github.id()));
    }

    @Override
    public void requireOrgAdmin(Caller caller, UUID organization) {
        if (!isOrgAdmin(caller, organization)) {
            throw DomainProblem.forbidden();
        }
    }

    @Override
    public void requireOrgView(Caller caller, UUID organization) {
        if (!canManageOrganization(caller) && !isOrgAdmin(caller, organization)) {
            throw DomainProblem.forbidden();
        }
    }

    /** An active maintainer of the project, or an org admin of its org (spec 007 FR-005). */
    private boolean maintains(Caller caller, UUID project) {
        return caller != null && (memberships.activeMaintainer(project, caller.userId(), clock.instant())
                || isOrgAdmin(caller, catalog.project(project).organizationId()));
    }
}
