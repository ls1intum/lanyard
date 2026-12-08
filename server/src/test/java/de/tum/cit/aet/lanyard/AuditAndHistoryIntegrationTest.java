package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Spec 015: the audit log by role (OVW-5) and other memberships on the review (OVW-4). */
class AuditAndHistoryIntegrationTest extends PhaseTwoIntegration {

    private UUID beta;

    private void betaWithMember() throws Exception {
        beta = project(org, "Beta", admin);
        processWork();
        UUID request = request(other, beta);
        access.appoint(beta, owner.tumId(), LocalDate.parse("2027-06-30"), admin.caller());
        processWork();
        response(signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), owner),
                200);
        processWork();
    }

    @Test
    void theScopeFollowsTheCallersRolesOnEveryCallUs1Fr001() throws Exception {
        betaWithMember();
        member(student);
        long all = count("SELECT count(*) FROM audit_event");
        long alpha = count("SELECT count(*) FROM audit_event WHERE project_id = ?", project);
        mvc.perform(signed(get("/api/audit-events"), student)).andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/audit-events"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(all));
        mvc.perform(signed(get("/api/audit-events").param("size", "100"), maintainer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(alpha))
                .andExpect(jsonPath("$.items[?(@.projectName == 'Beta')]").isEmpty());
        mvc.perform(signed(get("/api/audit-events").param("project", beta.toString()), maintainer))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(signed(get("/api/audit-events").param("size", "100"), owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.projectName == 'Beta')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.projectName == 'Alpha')]").isNotEmpty());
        // Once the appointment ends, the maintainer's scope is gone (DD-41).
        UUID appointment = sql.sql("SELECT id FROM membership WHERE user_id = ? AND role = 'MAINTAINER'")
                .param(maintainer.id()).query(UUID.class).single();
        sql.sql("UPDATE membership SET status = 'ENDED', ended_at = now(), end_reason = 'EXPIRED' WHERE id = ?")
                .param(appointment).update();
        mvc.perform(signed(get("/api/audit-events"), maintainer)).andExpect(status().isForbidden());
    }

    @Test
    void filtersSortingAndPagingUs2() throws Exception {
        member(student);
        mvc.perform(signed(get("/api/audit-events").param("size", "101"), admin))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(signed(get("/api/audit-events").param("action", "REQUEST_APPROVED"), admin))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].affectedUserTumId").value("student"))
                .andExpect(jsonPath("$.items[0].actorName").value("Test maintainer"))
                .andExpect(jsonPath("$.items[0].projectName").value("Alpha"));
        mvc.perform(signed(get("/api/audit-events").param("affectedUser", student.id().toString()), admin))
                .andExpect(jsonPath("$.items[?(@.affectedUserId != '" + student.id() + "')]").isEmpty());
        mvc.perform(signed(get("/api/audit-events").param("q", "student%"), admin))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(signed(get("/api/audit-events").param("from", NOW.plusSeconds(60).toString()), admin))
                .andExpect(jsonPath("$.total").value(0));
        var newest = response(signed(get("/api/audit-events").param("size", "1"), admin), 200);
        var oldest = response(signed(get("/api/audit-events").param("size", "1").param("sort", "oldest"), admin), 200);
        assertThat(newest.path("items").get(0).path("id").asLong())
                .isGreaterThan(oldest.path("items").get(0).path("id").asLong());
        var second = response(signed(get("/api/audit-events").param("size", "1").param("page", "1"), admin), 200);
        assertThat(second.path("items").get(0).path("id").asLong())
                .isLessThan(newest.path("items").get(0).path("id").asLong());
    }

    @Test
    void exportsAreDefusedAgainstSpreadsheetFormulasUs3() throws Exception {
        UUID membership = member(student);
        mvc.perform(signed(body(post("/api/memberships/{id}/extend", membership),
                Map.of("endDate", "2027-05-31", "reason", "=HYPERLINK(\"x\")")), maintainer))
                .andExpect(status().isNoContent());
        var csv = mvc.perform(signed(get("/api/audit-events").param("format", "csv"), maintainer))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"lanyard-audit.csv\""))
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).startsWith("occurredAt,actorType,actor").contains("\"'=HYPERLINK(\"\"x\"\")\"")
                .doesNotContain(",\"=HYPERLINK");
        mvc.perform(signed(get("/api/audit-events").param("format", "json"), maintainer)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'MEMBERSHIP_EXTENDED')].details").value("=HYPERLINK(\"x\")"));
        mvc.perform(signed(get("/api/audit-events").param("format", "xml"), maintainer))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void reviewersSeeTheRequestersOtherMembershipsUs4() throws Exception {
        betaWithMember();
        request(other, project);
        mvc.perform(signed(get("/api/projects/{id}/requests", project), maintainer))
                .andExpect(jsonPath("$.items[0].otherMemberships[0].projectName").value("Beta"))
                .andExpect(jsonPath("$.items[0].otherMemberships[0].role").value("DEVELOPER"));
    }
}
