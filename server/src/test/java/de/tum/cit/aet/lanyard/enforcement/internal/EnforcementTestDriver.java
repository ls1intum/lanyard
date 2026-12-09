package de.tum.cit.aet.lanyard.enforcement.internal;

import org.springframework.context.ApplicationContext;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

public final class EnforcementTestDriver {

    private EnforcementTestDriver() {
    }

    public static void apply(ApplicationContext context, ProvisioningCommands.Task task) {
        context.getBean(AdminAlerts.class).task(task);
    }

    public static void failures(ApplicationContext context) {
        context.getBean(FailureReports.class).send();
    }

    public static void alerts(ApplicationContext context) {
        var alerts = context.getBean(AdminAlerts.class);
        alerts.conduct();
        alerts.deliver();
    }

    public static int purgeAdminAlerts(ApplicationContext context) {
        return context.getBean(AdminAlerts.class).purge();
    }

    public static int purgeFailureRecipients(ApplicationContext context) {
        return context.getBean(FailureReports.class).purge();
    }

    public static int purgeRuns(ApplicationContext context) {
        return context.getBean(Reconciliation.class).purge();
    }
}
