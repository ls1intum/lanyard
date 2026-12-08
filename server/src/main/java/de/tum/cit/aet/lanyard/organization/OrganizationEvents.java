package de.tum.cit.aet.lanyard.organization;

import java.util.List;
import java.util.UUID;

/** Events that the organization module publishes for other modules. */
public interface OrganizationEvents {

    record TeamReady(UUID projectId, OrganizationCatalog.Role role) {
    }

    /**
     * A project is being deleted (PRJ-9, DD-35). Subscribers run in the publishing transaction while the project and
     * its teams still exist: Access Management ends the memberships, queues the removals and deletes the grants and
     * memberships.
     */
    record ProjectDeleted(UUID projectId, UUID organizationId, UUID actor) {
    }

    /**
     * An organization is being removed from Lanyard (spec 017). Nothing changes on GitHub: subscribers delete their
     * records of the org and its projects without queueing any GitHub change.
     */
    record OrganizationDeleted(UUID organizationId, long githubOrgId, List<UUID> projectIds, UUID actor) {
    }
}
