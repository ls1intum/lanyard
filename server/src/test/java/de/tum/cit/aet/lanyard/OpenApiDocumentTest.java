package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = { "spring.datasource.url=jdbc:h2:mem:openapi", "spring.liquibase.enabled=false",
        "springdoc.api-docs.enabled=true", "spring.jpa.hibernate.ddl-auto=none", "lanyard.server-start.record=false",
        "project-members-api-secret=" })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocumentTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper mapper;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry properties) {
        TestConfigurationValues.properties(properties, "http://localhost:9999");
    }

    @Test
    void matchesTheServerContract() throws Exception {
        String response = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        var doc = mapper.readTree(response);
        assertThat(doc.path("paths").has("/api/me")).isTrue();
        assertThat(doc.path("paths").has("/api/requests/{id}/approve")).isTrue();
        assertThat(doc.path("paths").has("/test/clock")).isFalse();
        assertThat(doc.path("paths").has("/webhooks/github")).isFalse();
        var activeMembers = doc.path("paths").path("/api/projects/{id}/members").path("get");
        assertThat(activeMembers.path("security").path(0).has("projectMembersBearer")).isTrue();
        assertThat(
                doc.path("components").path("securitySchemes").path("projectMembersBearer").path("scheme").asString())
                .isEqualTo("bearer");
        String output = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(doc) + "\n";
        Path target = Path.of(System.getProperty("lanyard.openapi.file"));
        if (Boolean.getBoolean("lanyard.openapi.update")) {
            Files.createDirectories(target.toAbsolutePath().getParent());
            Files.writeString(target, output);
        }
        else {
            assertThat(Files.readString(target)).as("Run ./gradlew updateApi after changing the HTTP contract")
                    .isEqualTo(output);
        }
    }

    @Test
    void exposesHealthButKeepsClockPrivate() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(post("/test/clock")).andExpect(status().isForbidden());
    }

    @Test
    void rejectsExternalMembershipRequestsWhenNoSecretIsConfigured() throws Exception {
        mvc.perform(get("/api/projects/not-a-uuid/members").header(HttpHeaders.AUTHORIZATION, "Bearer sample"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_project_members_token"));
    }
}
