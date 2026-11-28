package de.tum.cit.aet.lanyard.provisioning;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

public interface ProvisioningEvents {
    record TaskChanged(UUID taskId) {}
    record InstallationChanged(long installationId, long orgId, String login, String action) {}
    record GitHubChanged(long orgId, long installationId, String event, String action, JsonNode body) {}
}
