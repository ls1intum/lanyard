package de.tum.cit.aet.lanyard.organization;

import java.util.UUID;

public interface OrganizationEvents {
    record TeamReady(UUID projectId, OrganizationCatalog.Role role) {}
}
