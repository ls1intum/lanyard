package de.tum.cit.aet.lanyard.access.internal;

import java.util.UUID;

import org.springframework.context.ApplicationContext;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

public final class AccessTestDriver {

    private AccessTestDriver() {
    }

    public static void apply(ApplicationContext context, ProvisioningCommands.Task task) {
        context.getBean(MembershipLifecycle.class).apply(task);
    }

    public static void expireDue(ApplicationContext context) {
        context.getBean(ExpiryJob.class).run();
    }

    public static void expire(ApplicationContext context, UUID id) {
        context.getBean(MembershipLifecycle.class).expire(id);
    }

    public static int remind(ApplicationContext context) {
        return context.getBean(Notifications.class).remind();
    }

    public static int digest(ApplicationContext context) {
        return context.getBean(Notifications.class).digest();
    }

    public static int deleteInactiveAccounts(ApplicationContext context) {
        return context.getBean(AccountRetention.class).run();
    }
}
