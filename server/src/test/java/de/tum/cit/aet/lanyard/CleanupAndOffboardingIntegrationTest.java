package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.platform.SqlTime;

/** Spec 011 (cleanup modes, ORG-8) and spec 012 (offboarding, ACC-7). */
class CleanupAndOffboardingIntegrationTest extends PhaseTwoIntegration {

    private void cleanupMode(String mode, Person who, int expected) throws Exception {
        mvc.perform(signed(body(put("/api/organizations/{id}/cleanup-mode", org), Map.of("mode", mode)), who))
                .andExpect(status().is(expected));
    }

    private void revoke(UUID membership) throws Exception {
        mvc.perform(signed(post("/api/memberships/{id}/revoke", membership), maintainer))
                .andExpect(status().isNoContent());
        processWork();
    }

    private UUID dryRun() throws Exception {
        return uuid(response(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", true)), owner),
                202), "id");
    }

    @Test
    void manualModeKeepsPeopleInTheOrgUntilAnOrgAdminRemovesThemUs1Us2Sc001() throws Exception {
        cleanupMode("MANUAL", admin, 403);
        cleanupMode("MANUAL", owner, 200);
        revoke(member(student));
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'REMOVE_FROM_ORG'")).isZero();
        assertThat(UPSTREAM.activeUsers).contains("github-8");
        UPSTREAM.activeUsers.add("github-40");
        dryRun();
        mvc.perform(signed(get("/api/organizations/{id}/cleanup-list", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("MANUAL"))
                .andExpect(jsonPath("$.people[?(@.login == 'github-8')].managedBefore").value(true))
                .andExpect(jsonPath("$.people[?(@.login == 'github-40')].managedBefore").value(false));
        mvc.perform(signed(
                body(post("/api/organizations/{id}/cleanup-list/removals", org), Map.of("githubIds", List.of(8))),
                admin)).andExpect(status().isForbidden());
        mvc.perform(signed(
                body(post("/api/organizations/{id}/cleanup-list/removals", org), Map.of("githubIds", List.of(77))),
                owner)).andExpect(status().isUnprocessableContent());
        mvc.perform(signed(
                body(post("/api/organizations/{id}/cleanup-list/removals", org), Map.of("githubIds", List.of(8))),
                owner)).andExpect(status().isOk());
        processWork();
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-8").contains("github-40");
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'ORG_MEMBER_REMOVED'")).isEqualTo(1);
    }

    @Test
    void automaticModeRemovesOnlyFormerMembersInEnforcingRunsUs3Sc002() throws Exception {
        cleanupMode("MANUAL", owner, 200);
        revoke(member(student));
        UPSTREAM.activeUsers.add("github-40");
        dryRun();
        var preview = response(signed(
                body(put("/api/organizations/{id}/cleanup-mode", org), Map.of("mode", "AUTOMATIC", "preview", true)),
                owner), 200);
        assertThat(preview.path("peopleToRemove").asInt()).isEqualTo(1);
        cleanupMode("AUTOMATIC", owner, 200);
        UUID dry = dryRun();
        mvc.perform(signed(get("/api/reconciliation-runs/{id}/findings", dry), owner))
                .andExpect(jsonPath("$[?(@.subjectName == 'github-8')].plannedAction").value("REMOVE_FROM_ORG"))
                .andExpect(jsonPath("$[?(@.subjectName == 'github-8')].action").value("REPORTED"));
        mvc.perform(signed(body(put("/api/organizations/{id}/enforcement", org), Map.of("mode", "ENFORCING")), owner))
                .andExpect(status().isOk());
        UUID run = uuid(response(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", false)), owner),
                202), "id");
        mvc.perform(signed(get("/api/reconciliation-runs/{id}/findings", run), owner))
                .andExpect(jsonPath("$[?(@.subjectName == 'github-8')].action").value("REMOVED"))
                .andExpect(jsonPath("$[?(@.subjectName == 'github-40')].action").value("REPORTED"));
        processWork();
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-8").contains("github-40");
        assertThat(UPSTREAM.owners).contains("github-5");
    }

    @Test
    void offboardingEndsEverythingAndQueuesEveryExitUs1Us2Sc001() throws Exception {
        cleanupMode("MANUAL", owner, 200);
        member(student);
        UUID second = project(org, "Beta", admin);
        processWork();
        access.appoint(second, maintainer.tumId(), LocalDate.parse("2027-06-30"), admin.caller());
        processWork();
        request(student, second);
        mvc.perform(signed(get("/api/users").param("q", "stud"), student)).andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/users").param("q", "stud"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tumId").value("student"))
                .andExpect(jsonPath("$[0].openMemberships").value(1));
        mvc.perform(signed(post("/api/users/{id}/offboard", student.id()).param("preview", "true"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.applied").value(false))
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.grantsCancelled").value(1));
        assertThat(count("SELECT count(*) FROM membership WHERE user_id = ? AND status = 'ACTIVE'", student.id()))
                .isEqualTo(1);
        mvc.perform(signed(post("/api/users/{id}/offboard", admin.id()), admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("own_offboarding"));
        mvc.perform(signed(post("/api/users/{id}/offboard", student.id()), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.applied").value(true));
        assertThat(count("SELECT count(*) FROM membership WHERE user_id = ? AND status <> 'ENDED'", student.id()))
                .isZero();
        assertThat(
                count("SELECT count(*) FROM membership WHERE user_id = ? AND end_reason = 'OFFBOARDED'", student.id()))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM access_grant WHERE user_id = ? AND status = 'CANCELLED'", student.id()))
                .isEqualTo(1);
        // The org exit is queued although the org cleans up by hand (spec 012 FR-001, DD-34).
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'REMOVE_FROM_ORG'")).isEqualTo(1);
        processWork();
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-8");
        mvc.perform(signed(get("/api/users").param("q", "student"), admin))
                .andExpect(jsonPath("$[0].offboarded").value(true));
        // Signing in again ends the offboarded state; the next request shows the date (US3).
        sql.sql("UPDATE user_account SET last_sign_in_at = ? WHERE id = ?")
                .params(SqlTime.utc(NOW.plusSeconds(3600)), student.id()).update();
        time(NOW.plusSeconds(7200));
        UUID again = request(student, project);
        mvc.perform(signed(get("/api/projects/{id}/requests", project), maintainer))
                .andExpect(jsonPath("$.items[0].id").value(again.toString()))
                .andExpect(jsonPath("$.items[0].requester.offboardedAt").exists());
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'USER_OFFBOARDED'")).isEqualTo(1);
    }
}
