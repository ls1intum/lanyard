package de.tum.cit.aet.lanyard.access;

import java.util.Set;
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

    /** Org admins of the project's org and platform admins appoint, renew and remove maintainers (spec 007 FR-006). */
    void requireAppointment(Caller caller, UUID project);

    /** Whether the caller is an owner of the org on GitHub with a linked account (spec 007). */
    boolean isOrgAdmin(Caller caller, UUID organization);

    void requireOrgAdmin(Caller caller, UUID organization);

    /** Org admins of the org and platform admins. */
    void requireOrgView(Caller caller, UUID organization);

    boolean canListActiveProjectMembers(String bearerToken);

    /** Maintainers and org admins of the project, and platform admins, revoke memberships (spec 013 OVW-3). */
    void requireRevocation(Caller caller, UUID project);

    /** Which audit events the caller may read: all, or those of these orgs and projects (spec 015, DD-41). */
    record AuditScope(boolean all, Set<UUID> organizations, Set<UUID> projects) {
    }

    AuditScope auditScope(Caller caller);
}
