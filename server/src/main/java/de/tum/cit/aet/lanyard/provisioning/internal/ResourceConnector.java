package de.tum.cit.aet.lanyard.provisioning.internal;

import java.util.List;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.*;

public interface ResourceConnector {
    Result addMember(TaskRequest request, Payload payload);
    Result removeMember(Payload payload);
    List<String> listMembers(Org org, Team team);
}
