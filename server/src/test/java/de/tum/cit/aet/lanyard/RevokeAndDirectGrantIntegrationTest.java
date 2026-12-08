package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.access.AccessActions;

/** Spec 013 (revoke, withdraw, justification: OVW-3, REQ-7, REQ-8) and spec 014 (direct grants, REQ-9). */
class RevokeAndDirectGrantIntegrationTest extends PhaseTwoIntegration {

    private int revoke(UUID membership, Person who) throws Exception {
        return mvc
                .perform(signed(body(post("/api/memberships/{id}/revoke", membership), Map.of("comment", "Left")), who))
                .andReturn().getResponse().getStatus();
    }

    private UUID maintainerMembership() {
        return sql.sql("SELECT id FROM membership WHERE user_id = ? AND role = 'MAINTAINER'").param(maintainer.id())
                .query(UUID.class).single();
    }

    @Test
    void revocationIsForMaintainersOrgAdminsAndPlatformAdminsOnlyFr001() throws Exception {
        UUID membership = member(student);
        assertThat(revoke(membership, other)).isEqualTo(403);
        assertThat(revoke(membership, student)).isEqualTo(403);
        assertThat(revoke(maintainerMembership(), admin)).isEqualTo(409);
        assertThat(revoke(membership, owner)).isEqualTo(204);
        assertThat(revoke(membership, maintainer)).isEqualTo(409);
        assertThat(count("SELECT count(*) FROM membership WHERE id = ? AND end_reason = 'REVOKED'", membership))
                .isEqualTo(1);
        processWork();
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-8");
        assertThat(mails("student@example.test", "revoked")).isEqualTo(1);
        UUID second = member(other);
        assertThat(revoke(second, admin)).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'MEMBERSHIP_REVOKED'")).isEqualTo(2);
    }

    @Test
    void justificationIsShownToReviewersAndLimitedTo1000CharactersUs3() throws Exception {
        mvc.perform(signed(body(post("/api/projects/{id}/requests", project),
                Map.of("conductSha256", HASH, "duration", "P4M", "justification", "x".repeat(1001))), student))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("justification_too_long"));
        response(
                signed(body(post("/api/projects/{id}/requests", project),
                        Map.of("conductSha256", HASH, "duration", "P4M", "justification", "  Thesis work  ")), student),
                201);
        mvc.perform(signed(get("/api/projects/{id}/requests", project), maintainer))
                .andExpect(jsonPath("$.items[0].justification").value("Thesis work"));
        mvc.perform(signed(get("/api/me/requests"), student))
                .andExpect(jsonPath("$[0].justification").value("Thesis work"));
    }

    @Test
    void onlyTheRequesterWithdrawsAPendingRequestUs2() throws Exception {
        UUID request = request(student, project);
        mvc.perform(signed(post("/api/requests/{id}/withdraw", request), other)).andExpect(status().isNotFound());
        mvc.perform(signed(post("/api/requests/{id}/withdraw", request), student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));
        mvc.perform(signed(post("/api/requests/{id}/withdraw", request), student)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_pending"));
        mvc.perform(signed(get("/api/projects/{id}/requests", project), maintainer))
                .andExpect(jsonPath("$.items.length()").value(0));
        // A withdrawn request does not block a new one.
        request(student, project);
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'REQUEST_WITHDRAWN'")).isEqualTo(1);
    }

    @Test
    void aDirectGrantWaitsForAcceptanceBeforeAnythingReachesGitHubUs1Us2Fr002() throws Exception {
        revoke(member(student), maintainer);
        processWork();
        mvc.perform(signed(get("/api/projects/{id}/grant-candidates", project).param("q", "stud"), admin))
                .andExpect(status().isForbidden());
        // Someone without an earlier membership is no candidate.
        mvc.perform(signed(get("/api/projects/{id}/grant-candidates", project).param("q", "other"), maintainer))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(signed(get("/api/projects/{id}/grant-candidates", project).param("q", "stud"), owner))
                .andExpect(jsonPath("$[0].tumId").value("student"));
        mvc.perform(signed(body(post("/api/projects/{id}/direct-grants", project),
                Map.of("userId", student.id(), "duration", "P4M", "reason", " ")), maintainer))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(signed(body(post("/api/projects/{id}/direct-grants", project),
                Map.of("userId", student.id(), "reason", "Back for the course")), maintainer))
                .andExpect(status().isBadRequest());
        mvc.perform(signed(body(post("/api/projects/{id}/direct-grants", project),
                Map.of("userId", other.id(), "duration", "P4M", "reason", "New")), maintainer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("not_a_candidate"));
        UUID grant = uuid(response(signed(
                body(post("/api/projects/{id}/direct-grants", project),
                        Map.of("userId", student.id(), "duration", "P4M", "reason", "Back for the course")),
                maintainer), 201), "id");
        int tasksBefore = (int) count("SELECT count(*) FROM provisioning_task");
        assertThat(mails("student@example.test", "granted access")).isEqualTo(1);
        mvc.perform(signed(get("/api/me"), student))
                .andExpect(jsonPath("$.openSteps[?(@ == 'ACCEPT_GRANT')]").exists());
        mvc.perform(signed(get("/api/me/grants"), student)).andExpect(jsonPath("$[0].id").value(grant.toString()))
                .andExpect(jsonPath("$[0].reason").value("Back for the course"));
        mvc.perform(signed(get("/api/projects/{id}/direct-grants", project), maintainer))
                .andExpect(jsonPath("$[0].id").value(grant.toString()));
        processWork();
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-8");
        assertThat(count("SELECT count(*) FROM provisioning_task")).isEqualTo(tasksBefore);
        mvc.perform(signed(body(post("/api/grants/{id}/acceptance", grant), Map.of("conductSha256", "b".repeat(64))),
                student)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("conduct_changed"));
        mvc.perform(signed(body(post("/api/grants/{id}/acceptance", grant), Map.of("conductSha256", HASH)), other))
                .andExpect(status().isNotFound());
        mvc.perform(signed(body(post("/api/grants/{id}/acceptance", grant), Map.of("conductSha256", HASH)), student))
                .andExpect(status().isOk());
        processWork();
        // The automatic cleanup took the student out of the org, so the acceptance sends a new org invitation.
        assertThat(UPSTREAM.invitations.values()).anyMatch(invite -> invite.path("invitee_id").asLong() == 8);
        assertThat(count("SELECT count(*) FROM membership WHERE user_id = ? AND status <> 'ENDED'", student.id()))
                .isEqualTo(1);
        mvc.perform(signed(body(post("/api/grants/{id}/acceptance", grant), Map.of("conductSha256", HASH)), student))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("not_waiting"));
        mvc.perform(signed(get("/api/me/grants"), student)).andExpect(jsonPath("$.length()").value(0));
        assertThat(count("SELECT count(*) FROM audit_event WHERE action IN ('DIRECT_GRANT_CREATED',"
                + " 'DIRECT_GRANT_ACCEPTED')")).isEqualTo(2);
    }

    @Test
    void waitingGrantsCanBeCancelledAndLapseAfterTheTimeoutUs3Fr003() throws Exception {
        revoke(member(student), maintainer);
        revoke(member(other), maintainer);
        processWork();
        UUID first = uuid(response(signed(body(post("/api/projects/{id}/direct-grants", project),
                Map.of("userId", student.id(), "duration", "P4M", "reason", "Back")), maintainer), 201), "id");
        UUID second = uuid(response(signed(body(post("/api/projects/{id}/direct-grants", project),
                Map.of("userId", other.id(), "duration", "P4M", "reason", "Back")), owner), 201), "id");
        mvc.perform(signed(post("/api/grants/{id}/cancel", first), student)).andExpect(status().isForbidden());
        mvc.perform(signed(post("/api/grants/{id}/cancel", first), maintainer)).andExpect(status().isNoContent());
        mvc.perform(signed(post("/api/grants/{id}/cancel", first), maintainer)).andExpect(status().isConflict());
        var actions = context.getBean(AccessActions.class);
        assertThat(actions.lapseGrants()).isZero();
        time(NOW.plus(Duration.ofDays(31)));
        assertThat(actions.lapseGrants()).isEqualTo(1);
        mvc.perform(signed(body(post("/api/grants/{id}/acceptance", second), Map.of("conductSha256", HASH)), other))
                .andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM access_grant WHERE id = ? AND status = 'CANCELLED'", first))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'DIRECT_GRANT_LAPSED'")).isEqualTo(1);
        assertThat(mails("owner@example.test", "")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void aDirectExtensionMovesTheEndWithoutGitHubChangesUs4Fr004() throws Exception {
        UUID membership = member(student);
        int tasksBefore = (int) count("SELECT count(*) FROM provisioning_task");
        mvc.perform(signed(body(post("/api/memberships/{id}/extend", membership),
                Map.of("endDate", "2027-08-31", "reason", "Thesis")), student)).andExpect(status().isForbidden());
        mvc.perform(signed(body(post("/api/memberships/{id}/extend", membership),
                Map.of("endDate", "2030-08-31", "reason", "Thesis")), maintainer))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(signed(body(post("/api/memberships/{id}/extend", membership),
                Map.of("endDate", "2027-08-31", "reason", "Thesis")), maintainer)).andExpect(status().isNoContent());
        mvc.perform(signed(body(post("/api/memberships/{id}/extend", maintainerMembership()),
                Map.of("endDate", "2027-08-31", "reason", "Thesis")), owner)).andExpect(status().isConflict());
        // The end is the end of the chosen day in Berlin (spec 008).
        assertThat(count("SELECT count(*) FROM membership WHERE id = ? AND ends_at = '2027-09-01 00:00 Europe/Berlin'",
                membership)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM provisioning_task")).isEqualTo(tasksBefore);
        assertThat(mails("student@example.test", "extended")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'MEMBERSHIP_EXTENDED'")).isEqualTo(1);
    }
}
