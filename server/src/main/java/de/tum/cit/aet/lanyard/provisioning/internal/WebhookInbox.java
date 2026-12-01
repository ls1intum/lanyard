package de.tum.cit.aet.lanyard.provisioning.internal;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;
import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubFailure;

@Service
class WebhookInbox {

    private static final System.Logger LOG = System.getLogger(WebhookInbox.class.getName());

    private static final int MAX_ATTEMPTS = 5;

    private final GitHubDeliveryRepository deliveries;

    private final JsonMapper json;

    private final Clock clock;

    private final InstallationDirectory installations;

    private final ApplicationEventPublisher events;

    private final TransactionTemplate transactions;

    WebhookInbox(GitHubDeliveryRepository deliveries, JsonMapper json, Clock clock, InstallationDirectory installations,
            ApplicationEventPublisher events, PlatformTransactionManager transactionManager) {
        this.deliveries = deliveries;
        this.json = json;
        this.clock = clock;
        this.installations = installations;
        this.events = events;
        transactions = new TransactionTemplate(transactionManager);
    }

    void receive(String id, String event, JsonNode body, byte[] digest) {
        deliveries.receive(id, clock.instant(), event, json.writeValueAsString(body), digest);
    }

    record Delivery(String id, String event, JsonNode body, int attempts) {
    }

    private static final class DispatchFailure extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final transient Delivery delivery;

        DispatchFailure(Delivery delivery, RuntimeException cause) {
            super(cause);
            this.delivery = delivery;
        }
    }

    public boolean dispatchNext() {
        try {
            return Boolean.TRUE.equals(transactions.execute(status -> dispatch()));
        }
        catch (DispatchFailure failure) {
            recordFailure(failure.delivery, failure.getCause());
            return true;
        }
    }

    private boolean dispatch() {
        Optional<GitHubDelivery> item = deliveries.findDue(clock.instant(), Limit.of(1)).stream().findFirst();
        if (item.isEmpty()) {
            return false;
        }
        GitHubDelivery row = item.get();
        var delivery = new Delivery(row.id(), row.event(), json.readTree(row.body()), row.attempts());
        try {
            publish(delivery.event(), delivery.body());
        }
        catch (RuntimeException error) {
            throw new DispatchFailure(delivery, error);
        }
        row.processed(clock.instant());
        return true;
    }

    private void recordFailure(Delivery delivery, Throwable cause) {
        int attempts = delivery.attempts() + 1;
        var now = clock.instant();
        var retry = now.plus(Duration.ofMinutes(attempts));
        if (cause.getCause() instanceof GitHubFailure github && github.retryAt() != null
                && github.retryAt().isAfter(retry)) {
            retry = github.retryAt();
        }
        deliveries.recordFailure(delivery.id(), delivery.attempts(), attempts, retry,
                attempts < MAX_ATTEMPTS ? null : now);
        LOG.log(System.Logger.Level.WARNING, "GitHub delivery processing failed: delivery={0}, attempts={1}, error={2}",
                delivery.id(), attempts, cause.getClass().getSimpleName());
    }

    void purge() {
        deliveries.purgeBodies(clock.instant().minus(Duration.ofDays(7)));
    }

    private void publish(String event, JsonNode body) {
        String action = body.path("action").asString("");
        var installation = body.path("installation");
        long installationId = installation.path("id").asLong();
        if (event.equals("installation") || event.equals("installation_repositories")) {
            var account = installation.path("account");
            long org = account.path("id").asLong();
            if (org > 0 && installationId > 0 && "Organization".equals(account.path("type").asString())) {
                events.publishEvent(new ProvisioningEvents.InstallationChanged(installationId, org,
                        account.path("login").asString(),
                        event.equals("installation_repositories") ? "repositories_changed" : action));
            }
            return;
        }
        var organization = body.path("organization");
        long org = organization.path("id").asLong();
        if (!installations.isRegistered(installationId, org)) {
            return;
        }
        if ("organization".equals(event) && "renamed".equals(action)) {
            String login = organization.path("login").asString("");
            if (login.matches("[A-Za-z0-9-]{1,39}")) {
                installations.rename(org, login);
            }
        }
        if ("repository".equals(event) && "renamed".equals(action)) {
            var repository = body.path("repository");
            long id = repository.path("id").asLong();
            String name = repository.path("full_name").asString("");
            if (id <= 0 || !name.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
                return;
            }
            installations.repositoryRenamed(org, id, name);
        }
        events.publishEvent(new ProvisioningEvents.GitHubChanged(org, installationId, event, action, body));
    }
}
