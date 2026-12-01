package de.tum.cit.aet.lanyard.access.internal;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Service
class PermissionService implements PermissionCheck {

    private final MembershipStore memberships;

    private final Clock clock;

    PermissionService(MembershipStore memberships, Clock clock) {
        this.memberships = memberships;
        this.clock = clock;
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

    private boolean maintains(Caller caller, UUID project) {
        return caller != null && memberships.activeMaintainer(project, caller.userId(), clock.instant());
    }
}
