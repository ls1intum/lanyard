package de.tum.cit.aet.lanyard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.Period;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Spec 009: who sees which members, and the search and filters. */
class MemberOverviewIntegrationTest extends ServerIntegration {

    private Person admin;

    private Person owner;

    private Person maintainer;

    private Person student;

    private UUID org;

    private UUID alpha;

    private UUID beta;

    @BeforeEach
    void twoProjects() throws Exception {
        admin = person("admin", 0, true, false);
        owner = person("owner", 5, false, true);
        maintainer = person("maintainer", 7, false, true);
        student = person("ga12abc", 8, false, true);
        UPSTREAM.owners.add("github-5");
        org = linkAndVerify(admin);
        alpha = project(org, "Alpha", admin);
        beta = project(org, "Beta", admin);
        UPSTREAM.activeUsers.add("github-7");
        access.appoint(alpha, maintainer.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        access.appoint(beta, student.tumId(), LocalDate.parse("2027-01-31"), admin.caller());
        processWork();
        conduct();
        var request = access.request(alpha, HASH, Period.ofMonths(4), null, null, student.caller());
        access.approve(request.id(), true, null, maintainer.caller());
        processWork();
    }

    @Test
    void eachRoleSeesExactlyWhatOvw1AllowsSc001() throws Exception {
        mvc.perform(signed(get("/api/projects/{id}/memberships", alpha), maintainer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mvc.perform(signed(get("/api/projects/{id}/memberships", beta), maintainer)).andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/projects/{id}/memberships", alpha), student)).andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/organizations/{id}/memberships", org), maintainer))
                .andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/organizations/{id}/memberships", org), owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(signed(get("/api/memberships"), owner)).andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/memberships"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(signed(get("/api/projects/{id}/memberships", beta), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].tumId").value("ga12abc"))
                .andExpect(jsonPath("$.items[0].projectName").value("Beta"))
                .andExpect(jsonPath("$.items[0].githubLogin").value("github-8"))
                .andExpect(jsonPath("$.items[0].resourceState").value("INVITATION_SENT"))
                .andExpect(jsonPath("$.items[0].extensionPending").value(false));
    }

    @Test
    void searchesAndFiltersWithAndUs4() throws Exception {
        mvc.perform(signed(get("/api/memberships").param("q", "GA12"), admin)).andExpect(jsonPath("$.total").value(2));
        mvc.perform(signed(get("/api/memberships").param("q", "github-7"), admin))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].tumId").value("maintainer"));
        mvc.perform(signed(get("/api/memberships").param("q", "nobody"), admin))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(signed(get("/api/memberships").param("q", "ga12").param("role", "MAINTAINER"), admin))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].projectName").value("Beta"));
        mvc.perform(signed(get("/api/organizations/{id}/memberships", org).param("project", alpha.toString()), owner))
                .andExpect(jsonPath("$.total").value(2));
        mvc.perform(signed(get("/api/memberships").param("endsBefore", "2027-02-28"), admin))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].endsAt").exists());
        mvc.perform(
                signed(get("/api/memberships").param("sort", "project").param("size", "1").param("page", "1"), admin))
                .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].projectName").value("Alpha"));
        mvc.perform(signed(get("/api/memberships").param("status", "ENDED"), admin))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(signed(get("/api/memberships").param("size", "101"), admin))
                .andExpect(status().isUnprocessableContent());
    }
}
