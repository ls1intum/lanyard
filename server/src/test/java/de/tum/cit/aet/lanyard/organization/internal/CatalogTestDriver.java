package de.tum.cit.aet.lanyard.organization.internal;

import org.springframework.context.ApplicationContext;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

public final class CatalogTestDriver {

    private CatalogTestDriver() {
    }

    public static void apply(ApplicationContext context, ProvisioningCommands.Task task) {
        context.getBean(OrganizationOutcomes.class).apply(task);
    }
}
