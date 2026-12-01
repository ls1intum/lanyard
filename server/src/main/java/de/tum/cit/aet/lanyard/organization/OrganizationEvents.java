package de.tum.cit.aet.lanyard.organization;

import java.util.UUID;

/** Events that the organization module publishes for other modules. */
public interface OrganizationEvents {

    record TeamReady(UUID projectId, OrganizationCatalog.Role role) {
    }
}
