package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

@Service
class OrganizationOutcomes {

    private final CatalogService catalog;

    private final ProvisioningCommands provisioning;

    OrganizationOutcomes(CatalogService catalog, ProvisioningCommands provisioning) {
        this.catalog = catalog;
        this.provisioning = provisioning;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void apply(Task candidate) {
        var request = candidate.request();
        if (request.projectId() == null
                || request.type() != Type.CREATE_TEAM && request.type() != Type.SET_TEAM_REPO_ROLE
                        && request.type() != Type.REMOVE_TEAM_REPO && request.type() != Type.DELETE_TEAM) {
            return;
        }
        boolean exists = catalog.findProject(request.projectId()).isPresent();
        if (exists) {
            catalog.lockProject(request.projectId());
        }
        provisioning.lockUnapplied(candidate.id()).ifPresent(task -> {
            // A team task that finished after its project was deleted, such as DELETE_TEAM, has nothing to update
            // (PRJ-9).
            if (exists) {
                catalog.applyTeamOutcome(task);
            }
            provisioning.markApplied(task.id());
        });
    }
}
