package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class CatalogIntegrationTest extends ServerIntegration {

    @Test
    void linksAndVerifiesOrganizationsAndKeepsDetailsPrivate() throws Exception {
        var admin = person("admin", 0, true, false);
        var student = person("student", 0, false, false);
        mvc.perform(signed(body(post("/api/organizations"), Map.of("login", "sandbox")), student))
                .andExpect(status().isForbidden());
        UUID org = linkAndVerify(admin);
        mvc.perform(signed(body(post("/api/organizations"), Map.of("login", "sandbox")), admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("org_already_linked"));
        mvc.perform(get("/api/organizations")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("READY"));
        mvc.perform(get("/api/organizations/{id}", org)).andExpect(status().isOk())
                .andExpect(jsonPath("$.installation").doesNotExist());
        mvc.perform(signed(get("/api/organizations/{id}", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.installation.tutorial").isArray());
        UPSTREAM.repositorySelection = "selected";
        mvc.perform(signed(post("/api/organizations/{id}/verification", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.installation.problem").value("NOT_ALL_REPOSITORIES"));
        mvc.perform(signed(get("/api/organizations/{id}/repositories", org), admin)).andExpect(status().isConflict());
        UPSTREAM.repositorySelection = "all";
        int calls = UPSTREAM.calls.size();
        mvc.perform(get("/github/installed").param("installation_id", "5000")).andExpect(redirectedUrl("/installed"));
        assertThat(UPSTREAM.calls).hasSize(calls);
        assertThat(catalog.organization(org, false).state().name()).isEqualTo("PROBLEM");
        mvc.perform(signed(post("/api/organizations/{id}/verification", org), admin)).andExpect(status().isOk());
        mvc.perform(signed(get("/api/organizations/{id}/repositories", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void previewsTeamAndRepositoryChangesAndWaitsForActiveMaintainer() throws Exception {
        var admin = person("admin", 0, true, false);
        var maintainer = person("maintainer", 7, false, true);
        UUID org = linkAndVerify(admin);
        var draft = Map.of("name", "Alpha", "description", "Test project", "repositoryIds", List.of(41));
        mvc.perform(signed(body(post("/api/organizations/{id}/projects", org).param("preview", "true"), draft), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.teams[0].slug").value("alpha-developers"));
        assertThat(catalog.projects(org)).isEmpty();
        assertThat(UPSTREAM.teams).isEmpty();
        UUID project = project(org, "Alpha", admin);
        assertThat(catalog.project(project).ready()).isFalse();
        UPSTREAM.activeUsers.add("github-7");
        mvc.perform(signed(body(post("/api/projects/{id}/maintainers", project),
                Map.of("tumId", maintainer.tumId(), "endsAt", "2027-02-01")), admin)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.waitingFor").value("TEAM_SETUP"));
        assertThat(access.openState(project, true).open()).isFalse();
        processWork();
        assertThat(catalog.project(project).ready()).isTrue();
        assertThat(access.openState(project, true).open()).isTrue();
        assertThat(UPSTREAM.calls.stream().filter(call -> call.method().equals("PUT") && call.uri().contains("/repos/"))
                .map(call -> call.body().path("permission").asString()).toList())
                .containsExactlyInAnyOrder("push", "maintain");
        assertThat(UPSTREAM.calls.stream().filter(call -> call.uri().endsWith("/access_tokens"))
                .anyMatch(call -> call.body().path("repository_ids").path(0).asLong() == 41)).isTrue();
        mvc.perform(signed(body(put("/api/projects/{id}/accepts-requests", project), Map.of("acceptsRequests", false)),
                admin)).andExpect(status().isForbidden());
        mvc.perform(signed(body(put("/api/projects/{id}/accepts-requests", project), Map.of("acceptsRequests", false)),
                maintainer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.openForRequests.notOpenBecause[0]").value("REQUESTS_SWITCHED_OFF"));
        mvc.perform(signed(body(put("/api/projects/{id}/repositories", project).param("preview", "true"),
                Map.of("repositoryIds", List.of(42))), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.peopleLosingAccess").value(1)).andExpect(jsonPath("$.applied").value(false));
        assertThat(catalog.resource(project).repositories()).extracting(item -> item.githubRepoId())
                .containsExactly(41L);
        mvc.perform(signed(body(put("/api/projects/{id}/repositories", project), Map.of("repositoryIds", List.of(42))),
                admin)).andExpect(status().isOk());
        processWork();
        assertThat(catalog.resource(project).repositories()).extracting(item -> item.githubRepoId())
                .containsExactly(42L);
        assertThat(UPSTREAM.calls.stream()
                .filter(call -> call.method().equals("DELETE") && call.uri().endsWith("/repos/sandbox/first")))
                .hasSize(2);
        mvc.perform(signed(body(post("/api/organizations/{id}/projects", org), draft), admin))
                .andExpect(status().isConflict());
    }

    @Test
    void namesEveryExistingTeamInOneRefusal() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID org = linkAndVerify(admin);
        UPSTREAM.unknownTeam("beta-developers", null);
        UPSTREAM.unknownTeam("beta-maintainers", null);
        var draft = Map.of("name", "Beta", "description", "Test project", "repositoryIds", List.of(41));
        String both = "The GitHub teams beta-developers and beta-maintainers already exist";
        mvc.perform(signed(body(post("/api/organizations/{id}/projects", org).param("preview", "true"), draft), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refusals.length()").value(1))
                .andExpect(jsonPath("$.refusals[0]").value(both));
        mvc.perform(signed(body(post("/api/organizations/{id}/projects", org), draft), admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("team_exists"))
                .andExpect(jsonPath("$.detail").value(both));
        assertThat(catalog.projects(org)).isEmpty();
    }

    @Test
    void appointsAndRenewsPlaceholderAndRejectsOwnRenewal() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID project = project(linkAndVerify(admin), "Alpha", admin);
        var appointment = Map.of("tumId", " FUTURE ", "endsAt", "2027-03-22");
        var response = response(signed(body(post("/api/projects/{id}/maintainers", project), appointment), admin), 201);
        UUID user = uuid(response, "userId");
        assertThat(response.path("waitingFor").asString()).isEqualTo("SIGN_IN_AND_GITHUB_LINK");
        assertThat(users.get(user).tumId()).isEqualTo("future");
        mvc.perform(signed(body(post("/api/projects/{id}/maintainers", project), appointment), admin))
                .andExpect(status().isConflict());
        mvc.perform(signed(
                body(put("/api/projects/{id}/maintainers/{userId}", project, user), Map.of("endsAt", "2027-05-10")),
                admin)).andExpect(status().isOk()).andExpect(jsonPath("$.endsAt").value("2027-05-10"));
        mvc.perform(signed(body(put("/api/projects/{id}/maintainers/{userId}", project, admin.id()),
                Map.of("endsAt", "2027-05-10")), admin)).andExpect(status().isForbidden());
        mvc.perform(signed(body(post("/api/projects/{id}/maintainers", project),
                Map.of("tumId", admin.tumId(), "endsAt", "2027-05-10")), admin)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("own_appointment"));
        mvc.perform(signed(delete("/api/projects/{id}/maintainers/{userId}", project, user), admin))
                .andExpect(status().isNoContent());
        assertThat(access.maintainers(project)).isEmpty();
    }
}
