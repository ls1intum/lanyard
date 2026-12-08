package de.tum.cit.aet.lanyard;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@TestPropertySource(properties = "project-members-api-secret=" + ActiveProjectMembersIntegrationTest.TEST_SECRET)
class ActiveProjectMembersIntegrationTest extends ServerIntegration {

    static final String TEST_SECRET = "test-project-members-token";

    private static final String AUTHORIZATION = "Bearer " + TEST_SECRET;

    private static final String PATH = "/api/projects/{id}/members";

    @Test
    void requiresTheBearerSecretBeforeResolvingTheProject() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID project = project(linkAndVerify(admin), "Alpha", admin);
        unauthorized(get(PATH, project));
        unauthorized(get(PATH, project).cookie(admin.cookie()));
        unauthorized(get(PATH, project).header(HttpHeaders.AUTHORIZATION, "Bearer wrong"));
        unauthorized(get(PATH, project).header(HttpHeaders.AUTHORIZATION, "Bearer bad token"));
        unauthorized(get(PATH, project).header(HttpHeaders.AUTHORIZATION, AUTHORIZATION, "Bearer wrong"));
        unauthorized(get(PATH, project).param("access_token", TEST_SECRET));
        unauthorized(get(PATH, "not-a-uuid"));
        mvc.perform(head(PATH, project)).andExpect(status().isUnauthorized());
        mvc.perform(head(PATH, project).header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)).andExpect(status().isOk());
        mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("not_signed_in"));

        mvc.perform(authorized(project)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store")).andExpect(content().json("[]"));
        mvc.perform(authorized(UUID.randomUUID())).andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(get(PATH, "not-a-uuid").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    void listsCurrentProjectRolesAndExcludesElapsedMembershipsBeforeTheExpiryJobMem2() throws Exception {
        var admin = person("admin", 0, true, false);
        var alice = person("alice", 7, false, true);
        var bob = person("bob", 8, false, true);
        var former = person("former", 9, false, true);
        var differentProject = person("other", 10, false, true);
        UUID org = linkAndVerify(admin);
        UUID project = project(org, "Alpha", admin);
        UUID other = project(org, "Beta", admin);
        UPSTREAM.activeUsers.addAll(List.of("github-7", "github-8", "github-9", "github-10"));
        access.appoint(project, alice.tumId(), LocalDate.parse("2026-12-01"), admin.caller());
        access.appoint(project, former.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        access.appoint(project, "provisioning", LocalDate.parse("2027-03-10"), admin.caller());
        access.appoint(other, differentProject.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        processWork();
        access.remove(project, former.id(), admin.caller());
        conduct();
        var requested = access.request(project, HASH, Period.ofMonths(12), null, null, bob.caller());
        access.approve(requested.id(), true, null, alice.caller());
        access.appoint(project, bob.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        processWork();
        sql.sql("UPDATE user_account SET email = NULL WHERE id = ?").param(bob.id()).update();

        mvc.perform(authorized(project)).andExpect(status().isOk()).andExpect(content().json("""
                [
                  {"tumId":"alice","name":"Test alice","email":"alice@example.test","role":"maintainer"},
                  {"tumId":"bob","name":"Test bob","email":null,"role":"developer"},
                  {"tumId":"bob","name":"Test bob","email":null,"role":"maintainer"}
                ]
                """, JsonCompareMode.STRICT));
        time(access.ownMemberships(alice.caller()).getFirst().endsAt());
        mvc.perform(authorized(project)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tumId").value("bob")).andExpect(jsonPath("$[1].tumId").value("bob"));
    }

    private static MockHttpServletRequestBuilder authorized(UUID project) {
        return get(PATH, project).header(HttpHeaders.AUTHORIZATION, AUTHORIZATION);
    }

    private void unauthorized(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request).andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.code").value("invalid_project_members_token"));
    }
}
