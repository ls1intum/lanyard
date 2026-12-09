package de.tum.cit.aet.lanyard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.internal.AccessTestDriver;
import de.tum.cit.aet.lanyard.enforcement.internal.EnforcementTestDriver;
import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.organization.internal.CatalogTestDriver;
import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.SqlTime;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.internal.ProvisioningTestDriver;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("e2e")
abstract class ServerIntegration {

    static final String ACCESS_COOKIE = "__Host-lanyard_at";

    static final String REFRESH_COOKIE = "__Host-lanyard_rt";

    static final String CSRF_COOKIE = "__Host-lanyard_csrf";

    static final Instant NOW = GitHubAndKeycloakStub.NOW;

    static final String HASH = "a".repeat(64);

    static final GitHubAndKeycloakStub UPSTREAM = new GitHubAndKeycloakStub();

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JdbcClient sql;

    @Autowired
    ApplicationContext context;

    @Autowired
    UserDirectory users;

    @Autowired
    ProvisioningCommands tasks;

    @Autowired
    OrganizationCatalog catalog;

    @Autowired
    AccessWorkflow access;

    @Autowired
    JobRunner jobs;

    @MockitoBean
    Notifier mail;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry properties) {
        TestConfigurationValues.properties(properties, UPSTREAM.url());
        TumDirectoryStub.properties(properties);
        String jdbc = System.getenv("LANYARD_TEST_DATABASE");
        if (jdbc == null) {
            var image = DockerImageName
                    .parse("postgres@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328")
                    .asCompatibleSubstituteFor("postgres");
            var postgres = new PostgreSQLContainer(image);
            postgres.start();
            properties.add("spring.datasource.url", postgres::getJdbcUrl);
            properties.add("spring.datasource.username", postgres::getUsername);
            properties.add("spring.datasource.password", postgres::getPassword);
        }
        else {
            properties.add("spring.datasource.url", () -> jdbc);
            properties.add("spring.datasource.username", () -> "postgres");
            properties.add("spring.datasource.password", () -> "lanyard");
        }
    }

    @BeforeEach
    void reset() throws Exception {
        sql.sql("""
                TRUNCATE mail_outbox, membership_reminder, notification_preference, reconciliation_finding, reconciliation_run, legacy_exemption, failure_recipient, admin_alert, job_run, github_delivery, provisioning_task,
                    github_installation, github_repository_name, conduct_acceptance, conduct_copy, membership, access_grant, github_repository,
                    github_team, github_resource, project, github_org_owner, github_org, linked_account, user_account, audit_event
                RESTART IDENTITY CASCADE
                """)
                .update();
        UPSTREAM.reset();
        ProvisioningTestDriver.resetTokens(context);
        time(NOW);
    }

    void time(Instant instant) throws Exception {
        mvc.perform(post("/test/clock").contentType("application/json")
                .content(json.writeValueAsString(Map.of("set", instant)))).andExpect(status().isNoContent());
    }

    record Person(UUID id, String tumId, boolean admin, Cookie cookie) {

        Authentication.Caller caller() {
            return new Authentication.Caller(id, admin);
        }
    }

    Person person(String tum, long githubId, boolean admin, boolean picture) {
        var user = users.findOrCreatePlaceholder(tum);
        sql.sql("""
                UPDATE user_account SET name = ?, email = ?, last_platform_admin = ?, last_sign_in_at = ?,
                    oidc_issuer = ?, oidc_subject = ? WHERE id = ?
                """).params("Test " + tum, tum + "@example.test", admin, SqlTime.utc(NOW), UPSTREAM.issuer(),
                GitHubAndKeycloakStub.subject(tum), user.id()).update();
        if (githubId > 0) {
            sql.sql("INSERT INTO linked_account(user_id,github_id,login,linked_at) VALUES (?,?,?,?)")
                    .params(user.id(), githubId, "github-" + githubId, SqlTime.utc(NOW)).update();
        }
        if (picture) {
            users.confirmPicture(user.id());
        }
        return new Person(user.id(), tum, admin,
                token(tum, admin, NOW.plusSeconds(290 * 86400L), "lanyard", UPSTREAM.issuer()));
    }

    Cookie token(String tum, boolean admin, Instant expiry, String audience, String issuer) {
        return new Cookie(ACCESS_COOKIE, UPSTREAM.jwt(tum, admin, expiry, audience, issuer, null));
    }

    MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder request, Person person) {
        return signed(request, person.cookie(), csrfCookie(person.cookie()));
    }

    MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder request, Cookie access, Cookie csrf) {
        return request.cookie(access, csrf).header("X-CSRF-TOKEN", csrf.getValue());
    }

    /** Sign-in issues the CSRF cookie; without one, the first rejected write issues it, as for the web client. */
    Cookie csrfCookie(Cookie access) {
        try {
            return mvc.perform(put("/api/me/picture-confirmation").cookie(access)).andReturn().getResponse()
                    .getCookie(CSRF_COOKIE);
        }
        catch (Exception error) {
            throw new AssertionError("Could not read the session CSRF cookie", error);
        }
    }

    MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object data) {
        return request.contentType("application/json").content(json.writeValueAsString(data));
    }

    JsonNode response(MockHttpServletRequestBuilder builder, int expected) throws Exception {
        return json.readTree(
                mvc.perform(builder).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString());
    }

    UUID linkAndVerify(Person admin) throws Exception {
        UUID org = uuid(response(signed(body(post("/api/organizations"), Map.of("login", "sandbox")), admin), 201),
                "id");
        mvc.perform(signed(post("/api/organizations/{id}/verification", org), admin)).andExpect(status().isOk());
        return org;
    }

    UUID project(UUID org, String name, Person admin) throws Exception {
        var created = response(
                signed(body(post("/api/organizations/{id}/projects", org),
                        Map.of("name", name, "description", "Test project", "repositoryIds", List.of(41))), admin),
                201);
        return uuid(created, "id");
    }

    void processWork() {
        for (int i = 0; i < 50 && ProvisioningTestDriver.work(context); i++) {
            applyOutcomes();
        }
        applyOutcomes();
    }

    void applyOutcomes() {
        tasks.unappliedOutcomes(500).forEach(task -> {
            CatalogTestDriver.apply(context, task);
            AccessTestDriver.apply(context, task);
            EnforcementTestDriver.apply(context, task);
        });
    }

    void conduct() {
        sql.sql("INSERT INTO conduct_copy(html,source_url,sha256,fetched_at,first_attempt_at) VALUES (?,?,?,?,?)")
                .params("<p>Be kind.</p>", "https://conduct.example.test", HASH, SqlTime.utc(NOW), SqlTime.utc(NOW))
                .update();
    }

    static UUID uuid(JsonNode body, String key) {
        return UUID.fromString(body.required(key).asString());
    }
}
