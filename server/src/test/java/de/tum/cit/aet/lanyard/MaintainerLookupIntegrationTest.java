package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** Spec 019: the TUM ID lookup when appointing a maintainer, from Lanyard's users and the TUM directory. */
class MaintainerLookupIntegrationTest extends ServerIntegration {

    private JsonNode lookup(UUID project, String query, Person caller) throws Exception {
        return response(signed(get("/api/projects/{id}/maintainer-candidates", project).param("q", query), caller),
                200);
    }

    @Test
    void findsDirectoryPeopleAndLanyardUsersAndMarksWhoCannotBeAppointed() throws Exception {
        var admin = person("admin", 0, true, false);
        person("maintainer", 7, false, true);
        UUID project = project(linkAndVerify(admin), "Alpha", admin);

        var directory = lookup(project, "GE28d", admin);
        assertThat(directory.path("directory").asString()).isEqualTo("SEARCHED");
        assertThat(directory.path("people")).hasSize(1);
        var found = directory.path("people").path(0);
        assertThat(found.path("tumId").asString()).isEqualTo("ge28dih");
        assertThat(found.path("name").asString()).isEqualTo("Benjamin Sebastian Schmitz");
        assertThat(found.path("email").asString()).isEqualTo("benjamin.schmitz@tum.de");
        assertThat(found.path("inLanyard").asBoolean()).isFalse();
        assertThat(found.has("notAppointable")).isFalse();

        var local = lookup(project, "maint", admin).path("people").path(0);
        assertThat(local.path("tumId").asString()).isEqualTo("maintainer");
        assertThat(local.path("inLanyard").asBoolean()).isTrue();
        assertThat(local.path("githubLogin").asString()).isEqualTo("github-7");

        assertThat(lookup(project, "admin", admin).path("people").path(0).path("notAppointable").asString())
                .isEqualTo("YOURSELF");

        mvc.perform(signed(body(post("/api/projects/{id}/maintainers", project),
                Map.of("tumId", "ge28dih", "endsAt", "2027-03-01")), admin)).andExpect(status().isCreated());
        var appointed = lookup(project, "ge28dih", admin).path("people").path(0);
        assertThat(appointed.path("inLanyard").asBoolean()).isTrue();
        assertThat(appointed.path("notAppointable").asString()).isEqualTo("ALREADY_MAINTAINER");
        assertThat(appointed.path("name").asString()).as("the directory fills in a placeholder's name")
                .isEqualTo("Benjamin Sebastian Schmitz");

        var several = lookup(project, "be sch", admin).path("people");
        assertThat(several).extracting(person -> person.path("tumId").asString()).containsExactly("ge28dih", "ge47abc");
        assertThat(lookup(project, "g", admin).path("people")).isEmpty();
    }

    @Test
    void onlyThoseWhoAppointMaySearch() throws Exception {
        var admin = person("admin", 0, true, false);
        var maintainer = person("maintainer", 7, false, true);
        var student = person("student", 8, false, true);
        UUID project = project(linkAndVerify(admin), "Alpha", admin);
        mvc.perform(signed(body(post("/api/projects/{id}/maintainers", project),
                Map.of("tumId", maintainer.tumId(), "endsAt", "2027-03-01")), admin)).andExpect(status().isCreated());
        mvc.perform(signed(get("/api/projects/{id}/maintainer-candidates", project).param("q", "ge28"), maintainer))
                .andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/projects/{id}/maintainer-candidates", project).param("q", "ge28"), student))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/projects/{id}/maintainer-candidates", project).param("q", "ge28"))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                signed(get("/api/projects/{id}/maintainer-candidates", UUID.randomUUID()).param("q", "ge28"), admin))
                .andExpect(status().isNotFound());
    }
}
