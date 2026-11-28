package de.tum.cit.aet.lanyard.provisioning.internal;

import de.tum.cit.aet.lanyard.platform.SqlTime;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
class WebhookInbox {
    private final JdbcClient sql;
    private final JsonMapper json;
    private final Clock clock;
    private final InstallationDirectory installations;
    private final ApplicationEventPublisher events;

    WebhookInbox(JdbcClient sql, JsonMapper json, Clock clock, InstallationDirectory installations, ApplicationEventPublisher events) {
        this.sql = sql;
        this.json = json;
        this.clock = clock;
        this.installations = installations;
        this.events = events;
    }

    void receive(String id, String event, JsonNode body) {
        sql.sql("""
                INSERT INTO github_delivery(id, received_at, event, body) VALUES (?, ?, ?, ?::jsonb)
                ON CONFLICT (id) DO NOTHING
                """).params(id, SqlTime.utc(clock.instant()), event, json.writeValueAsString(body)).update();
    }

    record Delivery(String id, String event, JsonNode body) {}

    @Transactional
    public boolean dispatchNext() {
        Optional<Delivery> item = sql.sql("""
                SELECT id, event, body FROM github_delivery WHERE processed_at IS NULL
                ORDER BY received_at LIMIT 1 FOR UPDATE SKIP LOCKED
                """).query((row, index) -> new Delivery(row.getString(1), row.getString(2), json.readTree(row.getString(3))))
                .optional();
        if (item.isEmpty()) {
            return false;
        }
        Delivery delivery = item.get();
        publish(delivery.event(), delivery.body());
        sql.sql("UPDATE github_delivery SET processed_at = ? WHERE id = ?")
                .params(SqlTime.utc(clock.instant()), delivery.id()).update();
        return true;
    }

    void purge() {
        sql.sql("DELETE FROM github_delivery WHERE processed_at IS NOT NULL AND received_at < ?")
                .param(SqlTime.utc(clock.instant().minus(Duration.ofDays(7)))).update();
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
                        account.path("login").asString(), event.equals("installation_repositories") ? "repositories_changed" : action));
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
