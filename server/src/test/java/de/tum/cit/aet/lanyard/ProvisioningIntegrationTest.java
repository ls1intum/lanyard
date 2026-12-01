package de.tum.cit.aet.lanyard;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Failure;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Task;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.SqlTime;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;
import de.tum.cit.aet.lanyard.provisioning.internal.ProvisioningTestDriver;

class ProvisioningIntegrationTest extends ServerIntegration {

    @Test
    void verifiesRawWebhookDeduplicatesAndRenamesRegisteredOrganization() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID org = linkAndVerify(admin);
        String payload = """
                {"action":"renamed","installation":{"id":5000},"organization":{"id":1000,"login":"renamed"}}
                """;
        mvc.perform(post("/webhooks/github").content(payload).header("X-Hub-Signature-256", "sha256=" + "0".repeat(64)))
                .andExpect(status().isUnauthorized());
        deliver(payload, "delivery-one", "organization");
        deliver(payload, "delivery-one", "organization");
        assertThat(sql.sql("SELECT count(*) FROM github_delivery").query(Long.class).single()).isEqualTo(1);
        assertThat(ProvisioningTestDriver.deliver(context)).isTrue();
        assertThat(ProvisioningTestDriver.deliver(context)).isFalse();
        assertThat(catalog.organization(org, false).login()).isEqualTo("renamed");
        deliver(payload.replace("5000", "5001").replace("renamed", "untrusted"), "delivery-two", "organization");
        ProvisioningTestDriver.deliver(context);
        assertThat(catalog.organization(org, false).login()).isEqualTo("renamed");
        time(NOW.plus(Duration.ofDays(8)));
        ProvisioningTestDriver.purgeDeliveries(context);
        assertThat(sql.sql("SELECT body IS NULL FROM github_delivery").query(Boolean.class).list()).containsOnly(true);
        deliver(payload, "delivery-one", "organization");
        assertThat(ProvisioningTestDriver.deliver(context)).isFalse();
    }

    @Test
    void checksCurrentInstallationAndSkipsDuplicateVerificationAudit() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID org = linkAndVerify(admin);
        String installation = """
                {"action":"suspend","installation":{"id":5000,"account":{"id":1000,"type":"Organization","login":"sandbox"}}}
                """;
        deliver(installation, "install-1", "installation");
        assertThat(ProvisioningTestDriver.deliver(context)).isTrue();
        assertThat(catalog.organization(org, false).state().name()).isEqualTo("READY");
        assertThat(sql.sql("SELECT count(*) FROM audit_event WHERE action = 'INSTALLATION_VERIFIED'").query(Long.class)
                .single()).isEqualTo(1);
        UPSTREAM.suspended = true;
        deliver(installation.replace("suspend", "suspended"), "install-2", "installation");
        assertThat(ProvisioningTestDriver.deliver(context)).isTrue();
        assertThat(catalog.organization(org, false).state().name()).isEqualTo("PROBLEM");
    }

    @Test
    void retriesFailedDeliveryWithoutBlockingLaterWorkAndParksIt() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID org = linkAndVerify(admin);
        UPSTREAM.outage = true;
        deliver("""
                {"action":"created","installation":{"id":5000,"account":{"id":1000,"type":"Organization","login":"sandbox"}}}
                """,
                "broken", "installation");
        assertThat(ProvisioningTestDriver.deliver(context)).isTrue();
        deliver("""
                {"action":"renamed","installation":{"id":5000},"organization":{"id":1000,"login":"updated"}}
                """, "working", "organization");
        assertThat(ProvisioningTestDriver.deliver(context)).isTrue();
        assertThat(catalog.organization(org, false).login()).isEqualTo("updated");
        assertThat(ProvisioningTestDriver.deliver(context)).isFalse();
        long minutes = 0;
        for (int attempt = 1; attempt < 5; attempt++) {
            time(NOW.plus(Duration.ofMinutes(minutes += attempt)));
            assertThat(ProvisioningTestDriver.deliver(context)).isTrue();
        }
        assertThat(sql.sql("SELECT attempts FROM github_delivery WHERE id = 'broken' AND failed_at IS NOT NULL")
                .query(Integer.class).single()).isEqualTo(5);
        time(NOW.plus(Duration.ofDays(1)));
        assertThat(ProvisioningTestDriver.deliver(context)).isFalse();
    }

    @Test
    void signsAppJwtAndScopesInstallationTokens() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID org = linkAndVerify(admin);
        String bearer = UPSTREAM.calls.stream().filter(call -> call.uri().equals("/orgs/sandbox/installation"))
                .findFirst().orElseThrow().authorization();
        var parsed = SignedJWT.parse(bearer.substring("Bearer ".length()));
        assertThat(parsed.verify(new RSASSAVerifier(TestConfigurationValues.publicKey()))).isTrue();
        assertThat(parsed.getJWTClaimsSet().getIssuer()).isEqualTo("test-app");
        assertThat(parsed.getJWTClaimsSet().getIssueTime().toInstant()).isEqualTo(NOW.minusSeconds(60));
        assertThat(parsed.getJWTClaimsSet().getExpirationTime().toInstant()).isBeforeOrEqualTo(NOW.plusSeconds(600));
        UUID project = project(org, "Alpha", admin);
        processWork();
        assertThat(catalog.project(project).ready()).isTrue();
        assertThat(UPSTREAM.calls.stream().filter(call -> call.uri().equals("/app/installations/5000/access_tokens"))
                .map(call -> call.body().path("permissions").path("administration").asString("none")))
                .contains("write");
    }

    @Test
    void deduplicatesCancelsAndDoesNotOvertakeAnEarlierTaskInTheSameLane() throws Exception {
        var member = UUID.randomUUID();
        var org = new Org(1000, "sandbox", 5000);
        var user = new User(8, "github-8");
        var team = new Team(500L, "alpha-developers", "DEVELOPER");
        var add = TaskRequests.member(Type.ADD_MEMBER, null, member, org, team, user, null);
        UUID added = tasks.queue(add);
        assertThat(tasks.queue(add)).isEqualTo(added);
        UUID leaving = tasks.queue(TaskRequests.removeOrg(null, org, user));
        sql.sql("UPDATE provisioning_task SET next_attempt_at = ? WHERE id = ?")
                .params(SqlTime.utc(NOW.plusSeconds(60)), added).update();
        assertThat(ProvisioningTestDriver.work(context)).isFalse();
        assertThat(tasks.cancelPending(add.dedupeKey())).isTrue();
        assertThat(tasks.cancelPending(add.dedupeKey())).isFalse();
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(sql.sql("SELECT last_error FROM provisioning_task WHERE id = ?").param(leaving).query(String.class)
                .single()).isEqualTo("GitHub installation is paused");
        assertThat(tasks.tasksOf(member)).singleElement().extracting(task -> task.result().outcome())
                .isEqualTo(Outcome.CANCELLED);
        assertThat(tasks.unappliedOutcomes(10)).hasSize(1);
    }

    @Test
    void backsOffRetriesAndStopsAtPermanentFailure() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID orgId = linkAndVerify(admin);
        Org org = catalog.githubOrg(orgId);
        var member = UUID.randomUUID();
        var missingUser = new User(99, "github-99");
        tasks.queue(TaskRequests.member(Type.ADD_MEMBER, null, member, org, new Team(5L, "alpha", "DEVELOPER"),
                missingUser, null));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.tasksOf(member)).singleElement().satisfies(task -> {
            assertThat(task.status()).isEqualTo(Status.FAILED);
            assertThat(task.failure()).isEqualTo(Failure.USER_GONE);
            assertThat(task.attempts()).isEqualTo(1);
        });
        UUID retry = tasks.queue(TaskRequests.removeOrg(null, org, new User(8, "github-8")));
        UPSTREAM.outage = true;
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(ProvisioningTestDriver.work(context)).isFalse();
        assertThat(sql.sql("SELECT attempts FROM provisioning_task WHERE id = ?").param(retry).query(Integer.class)
                .single()).isEqualTo(1);
        long total = 0;
        for (int step = 0; step < 6; step++) {
            total += 60L << step;
            time(NOW.plusSeconds(total));
            assertThat(ProvisioningTestDriver.work(context)).isTrue();
        }
        assertThat(tasks.outcome(retry)).get().extracting(Task::failure).isEqualTo(Failure.RETRIES_EXHAUSTED);
        time(NOW.plus(Duration.ofDays(1)));
        assertThat(tasks.requeueFailed(NOW.plus(Duration.ofDays(1)))).isEqualTo(1);
        assertThat(tasks.tasksOf(member).getFirst().failure()).isEqualTo(Failure.USER_GONE);
    }

    @Test
    void plainForbiddenFailsAtOnceWithoutPausingTheInstallationFr022() throws Exception {
        var admin = person("admin", 0, true, false);
        Org org = catalog.githubOrg(linkAndVerify(admin));
        UPSTREAM.activeUsers.addAll(List.of("github-8", "github-9"));
        UPSTREAM.scripted.put("DELETE /orgs/sandbox/memberships/github-8",
                new GitHubAndKeycloakStub.Scripted(403,
                        Map.of("x-ratelimit-remaining", "4999", "x-ratelimit-reset",
                                Long.toString(NOW.plusSeconds(3600).getEpochSecond())),
                        Map.of("message", "Resource not accessible by integration")));
        UUID forbidden = tasks.queue(TaskRequests.removeOrg(null, org, new User(8, "github-8")));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.outcome(forbidden)).get().satisfies(task -> {
            assertThat(task.status()).isEqualTo(Status.FAILED);
            assertThat(task.failure()).isEqualTo(Failure.PERMANENT);
            assertThat(task.attempts()).isEqualTo(1);
        });
        assertThat(tasks.unreportedFailures(10)).extracting(Task::id).contains(forbidden);
        UUID next = tasks.queue(TaskRequests.removeOrg(null, org, new User(9, "github-9")));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.outcome(next)).get().extracting(task -> task.result().outcome()).isEqualTo(Outcome.REMOVED);
    }

    @Test
    void rateLimitsWaitWithoutUsingAnAttemptFr007Fr022() throws Exception {
        var admin = person("admin", 0, true, false);
        Org org = catalog.githubOrg(linkAndVerify(admin));
        UPSTREAM.activeUsers.add("github-8");
        String delete = "DELETE /orgs/sandbox/memberships/github-8";
        // Runs before NOW so that the installation's pause ends before any other test starts.
        Instant start = NOW.minus(Duration.ofDays(30));
        time(start);
        UUID id = tasks.queue(TaskRequests.removeOrg(null, org, new User(8, "github-8")));
        UPSTREAM.scripted.put(delete, new GitHubAndKeycloakStub.Scripted(429, Map.of("retry-after", "120"), Map.of()));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertWaiting(id, start.plusSeconds(120));
        assertThat(ProvisioningTestDriver.work(context)).isFalse();

        Instant second = start.plusSeconds(121);
        time(second);
        UPSTREAM.scripted.put(delete,
                new GitHubAndKeycloakStub.Scripted(403, Map.of("retry-after", "30", "x-ratelimit-remaining", "4999"),
                        Map.of("message", "You have exceeded a secondary rate limit")));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertWaiting(id, second.plusSeconds(30));

        Instant third = second.plusSeconds(31);
        time(third);
        Instant reset = third.plusSeconds(600);
        UPSTREAM.scripted.put(delete, new GitHubAndKeycloakStub.Scripted(403,
                Map.of("x-ratelimit-remaining", "0", "x-ratelimit-reset", Long.toString(reset.getEpochSecond())),
                Map.of("message", "API rate limit exceeded")));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertWaiting(id, reset);

        time(reset.plusSeconds(1));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.outcome(id)).get().satisfies(task -> {
            assertThat(task.result().outcome()).isEqualTo(Outcome.REMOVED);
            assertThat(task.attempts()).isZero();
        });
    }

    @Test
    void invitationQuotaWaitsUntilNextBerlinDayAndOtherRefusalsFailFr011() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID orgId = linkAndVerify(admin);
        UUID project = project(orgId, "Alpha", admin);
        processWork();
        Org org = catalog.githubOrg(orgId);
        Team team = catalog.target(project, OrganizationCatalog.Role.DEVELOPER).orElseThrow().team();
        String invite = "POST /orgs/sandbox/invitations";
        UUID quota = UUID.randomUUID();
        tasks.queue(TaskRequests.member(Type.ADD_MEMBER, project, quota, org, team, new User(8, "github-8"), null));
        UPSTREAM.scripted.put(invite, refusal("base", "custom", "Over invitation rate limit"));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        UUID quotaTask = tasks.tasksOf(quota).getFirst().id();
        // NOW is 2026-11-28 13:00 in Berlin, so the next Berlin day starts at 23:00 UTC.
        assertWaiting(quotaTask, Instant.parse("2026-11-28T23:00:00Z"));

        time(Instant.parse("2026-11-28T23:00:00Z"));
        UPSTREAM.scripted.put(invite, refusal("invitee_id", "invalid", "Invitee is not a valid user"));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.tasksOf(quota).getFirst()).satisfies(task -> {
            assertThat(task.status()).isEqualTo(Status.FAILED);
            assertThat(task.failure()).isEqualTo(Failure.USER_GONE);
            assertThat(task.attempts()).isEqualTo(1);
        });

        UUID other = UUID.randomUUID();
        tasks.queue(TaskRequests.member(Type.ADD_MEMBER, project, other, org, team, new User(9, "github-9"), null));
        UPSTREAM.scripted.put(invite, refusal("team_ids", "invalid", "Team ids are not valid"));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.tasksOf(other).getFirst()).satisfies(task -> {
            assertThat(task.status()).isEqualTo(Status.FAILED);
            assertThat(task.failure()).isEqualTo(Failure.PERMANENT);
        });
    }

    @Test
    void removalFromOrgCancelsAPendingInvitationFr013() throws Exception {
        var admin = person("admin", 0, true, false);
        Org org = catalog.githubOrg(linkAndVerify(admin));
        UPSTREAM.invitations.put(77L, json.valueToTree(Map.of("invitee_id", 8, "team_ids", List.of())));
        UUID id = tasks.queue(TaskRequests.removeOrg(null, org, new User(8, "github-8")));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        assertThat(tasks.outcome(id)).get().extracting(task -> task.result().outcome()).isEqualTo(Outcome.REMOVED);
        assertThat(UPSTREAM.calls).anyMatch(
                call -> call.method().equals("DELETE") && call.uri().equals("/orgs/sandbox/memberships/github-8"));
        assertThat(UPSTREAM.calls).noneMatch(call -> call.uri().startsWith("/orgs/sandbox/members/"));
        assertThat(UPSTREAM.invitations).isEmpty();
    }

    private void assertWaiting(UUID id, Instant until) {
        var row = sql.sql("SELECT status, attempts, next_attempt_at FROM provisioning_task WHERE id = ?").param(id)
                .query((result, index) -> List.<Object>of(result.getString(1), result.getInt(2),
                        result.getTimestamp(3).toInstant()))
                .single();
        assertThat(row).containsExactly("PENDING", 0, until);
    }

    private static GitHubAndKeycloakStub.Scripted refusal(String field, String code, String message) {
        return new GitHubAndKeycloakStub.Scripted(422, Map.of(), Map.of("message", "Validation Failed", "errors", List
                .of(Map.of("resource", "OrganizationInvitation", "field", field, "code", code, "message", message))));
    }

    @Test
    void jobRunnerLocksOverlappingRunsAndRecordsFailure() throws Exception {
        var started = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<Boolean> run = executor.submit(() -> jobs.run("job", () -> {
                started.countDown();
                try {
                    if (!finish.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Test did not release job");
                    }
                }
                catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(error);
                }
            }));
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(jobs.run("job", () -> {
                    throw new AssertionError();
                })).isFalse();
            }
            finally {
                finish.countDown();
            }
            assertThat(run.get()).isTrue();
        }
        assertThat(sql.sql("SELECT succeeded FROM job_run WHERE name = 'job'").query(Boolean.class).list())
                .containsExactly(true);
    }

    void deliver(String body, String delivery, String event) throws Exception {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(TestConfigurationValues.WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"));
        String signature = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        mvc.perform(post("/webhooks/github").content(body).header("X-Hub-Signature-256", signature)
                .header("X-GitHub-Delivery", delivery).header("X-GitHub-Event", event))
                .andExpect(status().isAccepted());
    }
}
