package de.tum.cit.aet.lanyard.provisioning.internal;

import java.util.List;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Payload;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Result;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.TaskRequest;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;

public interface ResourceConnector {

    Result addMember(TaskRequest request, Payload payload);

    Result removeMember(Payload payload);

    List<String> listMembers(Org org, Team team);
}
