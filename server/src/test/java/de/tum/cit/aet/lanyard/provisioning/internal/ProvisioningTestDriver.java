package de.tum.cit.aet.lanyard.provisioning.internal;

import org.springframework.context.ApplicationContext;

import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway;

public final class ProvisioningTestDriver {

    private ProvisioningTestDriver() {
    }

    public static void resetTokens(ApplicationContext context) {
        context.getBean(GitHubGateway.class).invalidate(5000);
    }

    public static boolean work(ApplicationContext context) {
        return context.getBean(ProvisioningWorker.class).executeNext();
    }

    public static void watch(ApplicationContext context) {
        context.getBean(Tasks.class).invitations(null).forEach(context.getBean(ProvisioningWorker.class)::watch);
    }

    public static boolean deliver(ApplicationContext context) {
        return context.getBean(WebhookInbox.class).dispatchNext();
    }

    public static void purgeDeliveries(ApplicationContext context) {
        context.getBean(WebhookInbox.class).purge();
    }
}
