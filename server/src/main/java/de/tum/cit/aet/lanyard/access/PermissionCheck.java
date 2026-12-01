package de.tum.cit.aet.lanyard.access;

import java.util.UUID;

import de.tum.cit.aet.lanyard.identity.Authentication.Caller;

/** Decides who may do what. Controllers delegate every authorization decision here. */
public interface PermissionCheck {

    void requirePlatformAdmin(Caller caller);

    void requireMaintainer(Caller caller, UUID project);

    void requireReview(Caller caller, UUID project);

    void requireDecision(Caller caller, UUID project, UUID requester);

    boolean canSeeProjectDetails(Caller caller, UUID project);

    boolean canManageOrganization(Caller caller);

    boolean canListActiveProjectMembers(String bearerToken);
}
