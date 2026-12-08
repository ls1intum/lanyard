package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;

import java.util.List;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationEvents;

/**
 * Ends and deletes the access of deleted projects (PRJ-9, DD-35) and of orgs removed from Lanyard (spec 017). Runs in
 * the transaction that deletes them.
 */
@Component
class ProjectRemoval {

    private final MembershipStore members;

    private final GrantStore grants;

    private final UserDirectory users;

    private final MembershipLifecycle lifecycle;

    ProjectRemoval(MembershipStore members, GrantStore grants, UserDirectory users, MembershipLifecycle lifecycle) {
        this.members = members;
        this.grants = grants;
        this.users = users;
        this.lifecycle = lifecycle;
    }

    /**
     * Ends every pending or active membership of both roles and queues the removals and org exits, then deletes the
     * grants and memberships. Open requests and direct grants go with them.
     */
    @EventListener
    public void projectDeleted(OrganizationEvents.ProjectDeleted event) {
        for (var candidate : members.openInProject(event.projectId())) {
            users.lock(candidate.user());
            members.find(candidate.id())
                    .ifPresent(member -> lifecycle.end(member, EndReason.REVOKED, event.actor(), false, false));
        }
        delete(List.of(event.projectId()));
    }

    /** Deletes the records only: nothing is removed on GitHub when an org leaves Lanyard (spec 017). */
    @EventListener
    public void organizationDeleted(OrganizationEvents.OrganizationDeleted event) {
        if (!event.projectIds().isEmpty()) {
            delete(event.projectIds());
        }
    }

    private void delete(List<UUID> projects) {
        grants.unlinkProjects(projects);
        members.deleteProjects(projects);
        grants.deleteProjects(projects);
    }
}
