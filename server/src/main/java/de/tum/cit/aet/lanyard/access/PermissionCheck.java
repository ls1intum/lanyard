package de.tum.cit.aet.lanyard.access;

import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import java.util.UUID;

public interface PermissionCheck {
    void requirePlatformAdmin(Caller caller);
    void requireMaintainer(Caller caller, UUID project);
    void requireReview(Caller caller, UUID project);
    void requireDecision(Caller caller, UUID project, UUID requester);
    boolean canSeeProjectDetails(Caller caller, UUID project);
    boolean canManageOrganization(Caller caller);
}
