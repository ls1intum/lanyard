package de.tum.cit.aet.lanyard.organization.internal;

import org.springframework.context.ApplicationContext;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

public final class CatalogTestDriver {

    private CatalogTestDriver() {
    }

    public static void apply(ApplicationContext context, ProvisioningCommands.Task task) {
        context.getBean(OrganizationOutcomes.class).apply(task);
    }

    public static void readStaleOwners(ApplicationContext context) {
        context.getBean(OwnerReads.class).readStale();
    }

    public static int purgeExemptions(ApplicationContext context) {
        return context.getBean(EnforcementSettings.class).purgeExemptions();
    }

    public static void readAllOwners(ApplicationContext context) {
        context.getBean(OwnerReads.class).readAll();
    }
}
