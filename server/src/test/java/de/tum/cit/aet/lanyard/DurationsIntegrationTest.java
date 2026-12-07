package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.RequestStatus;
import de.tum.cit.aet.lanyard.access.internal.AccessTestDriver;
import de.tum.cit.aet.lanyard.provisioning.internal.ProvisioningTestDriver;

/** Spec 008: presets and custom end dates, approval with another end date, extensions and late extensions. */
class DurationsIntegrationTest extends ServerIntegration {

    private Person maintainer;

    private Person student;

    private UUID project;

    @BeforeEach
    void projectWithMaintainer() throws Exception {
        var admin = person("admin", 0, true, false);
        maintainer = person("maintainer", 7, false, true);
        student = person("student", 8, false, true);
        project = project(linkAndVerify(admin), "Alpha", admin);
        UPSTREAM.activeUsers.add("github-7");
        access.appoint(project, maintainer.tumId(), LocalDate.parse("2027-11-20"), admin.caller());
        processWork();
        conduct();
    }

    @Test
    void validatesThePeriodOfARequestUs1() throws Exception {
        mvc.perform(signed(get("/api/access-periods"), student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.presets[0]").value("P1M")).andExpect(jsonPath("$.presets[4]").value("P12M"))
                .andExpect(jsonPath("$.maxDuration").value("P12M"));
        assertThat(requestStatus(Map.of("conductSha256", HASH))).isEqualTo(400);
        assertThat(requestStatus(Map.of("conductSha256", HASH, "duration", "P4M", "endDate", "2027-01-31")))
                .isEqualTo(400);
        assertThat(requestCode(Map.of("conductSha256", HASH, "duration", "P2M"), 422)).isEqualTo("unknown_duration");
        // NOW is 2026-11-28 in Europe/Berlin.
        assertThat(requestCode(Map.of("conductSha256", HASH, "endDate", "2026-11-28"), 422))
                .isEqualTo("end_date_out_of_range");
        assertThat(requestCode(Map.of("conductSha256", HASH, "endDate", "2027-11-29"), 422))
                .isEqualTo("end_date_out_of_range");
        mvc.perform(signed(body(post("/api/projects/{id}/requests", project),
                Map.of("conductSha256", HASH, "endDate", "2027-11-28")), student)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("NEW"))
                .andExpect(jsonPath("$.requestedEndDate").value("2027-11-28"))
                .andExpect(jsonPath("$.period").value("until 28 November 2027"));
    }

    @Test
    void presetCountsFromJoiningAndCustomDateIsKeptSc002() throws Exception {
        UUID preset = request(Map.of("conductSha256", HASH, "duration", "P4M"));
        approve(preset, null, 200);
        processWork();
        Instant join = Instant.parse("2026-12-01T09:00:00Z");
        join(join);
        var membership = access.ownMemberships(student.caller()).getFirst();
        assertThat(membership.status()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(membership.endsAt()).isEqualTo(Instant.parse("2027-04-01T22:00:00Z"));

        var other = person("other", 9, false, true);
        UUID custom = uuid(response(signed(body(post("/api/projects/{id}/requests", project),
                Map.of("conductSha256", HASH, "endDate", "2027-06-30")), other), 201), "id");
        approve(custom, null, 200);
        processWork();
        time(Instant.parse("2026-12-07T09:00:00Z"));
        UPSTREAM.activeUsers.add("github-9");
        UPSTREAM.joinedTeams.add("alpha-developers/memberships/github-9");
        ProvisioningTestDriver.watch(context);
        applyOutcomes();
        assertThat(access.ownMemberships(other.caller()).getFirst().endsAt())
                .isEqualTo(Instant.parse("2027-06-30T22:00:00Z"));
    }

    @Test
    void approvalEndDateStaysWithinTheCapUs2() throws Exception {
        UUID id = request(Map.of("conductSha256", HASH, "endDate", "2026-12-05"));
        mvc.perform(signed(
                body(post("/api/requests/{id}/approve", id), Map.of("pictureConfirmed", true, "endDate", "2027-11-29")),
                maintainer)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("end_date_out_of_range"));
        mvc.perform(signed(get("/api/projects/{id}/requests", project), maintainer))
                .andExpect(jsonPath("$.items[0].latestEndDate").value("2027-11-28"))
                .andExpect(jsonPath("$.items[0].requestedEndDate").value("2026-12-05"));
        time(Instant.parse("2026-12-10T12:00:00Z"));
        assertThat(approve(id, null, 422).path("code").asString()).isEqualTo("end_date_passed");
        approve(id, "2027-02-28", 200);
        assertThat(sql.sql("SELECT ends_at FROM membership WHERE user_id = ?").param(student.id()).query(Instant.class)
                .single()).isEqualTo(Instant.parse("2027-02-28T23:00:00Z"));
    }

    @Test
    void extendsAnActiveMembershipWithoutGitHubChangesUs3Us4Sc003() throws Exception {
        UUID first = request(Map.of("conductSha256", HASH, "endDate", "2027-03-31"));
        approve(first, null, 200);
        processWork();
        join(Instant.parse("2026-12-01T09:00:00Z"));
        UUID membership = access.ownMemberships(student.caller()).getFirst().id();
        var path = "/api/memberships/{id}/extension-requests";
        mvc.perform(signed(body(post(path, membership), Map.of("conductSha256", HASH, "duration", "P1M")), maintainer))
                .andExpect(status().isNotFound());
        mvc.perform(
                signed(body(post(path, membership), Map.of("conductSha256", HASH, "endDate", "2027-03-01")), student))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(signed(body(post(path, membership), Map.of("conductSha256", "b".repeat(64), "duration", "P1M")),
                student)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("conduct_changed"));
        UUID extension = uuid(response(
                signed(body(post(path, membership), Map.of("conductSha256", HASH, "duration", "P1M")), student), 201),
                "id");
        mvc.perform(signed(body(post(path, membership), Map.of("conductSha256", HASH, "duration", "P1M")), student))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("request_open"));
        mvc.perform(signed(get("/api/projects/{id}/requests", project), maintainer))
                .andExpect(jsonPath("$.items[0].kind").value("RENEW"))
                .andExpect(jsonPath("$.items[0].requestedEndDate").value("2027-04-30"))
                .andExpect(jsonPath("$.items[0].currentEndsAt").value("2027-03-31T22:00:00Z"));
        long calls = UPSTREAM.calls.size();
        long tasksBefore = taskCount();
        approve(extension, null, 200);
        processWork();
        assertThat(taskCount()).isEqualTo(tasksBefore);
        assertThat(UPSTREAM.calls).hasSize((int) calls);
        var member = access.ownMemberships(student.caller()).getFirst();
        assertThat(member.endsAt()).isEqualTo(Instant.parse("2027-04-30T22:00:00Z"));
        assertThat(sql.sql("SELECT count(*) FROM audit_event WHERE action IN ('EXTENSION_REQUESTED', "
                + "'EXTENSION_APPROVED', 'MEMBERSHIP_EXTENDED')").query(Long.class).single()).isEqualTo(3);
    }

    @Test
    void openExtensionSurvivesExpiryAndCreatesANewMembershipUs5Sc004() throws Exception {
        UUID first = request(Map.of("conductSha256", HASH, "endDate", "2026-12-31"));
        approve(first, null, 200);
        processWork();
        join(Instant.parse("2026-12-01T09:00:00Z"));
        UUID membership = access.ownMemberships(student.caller()).getFirst().id();
        UUID extension = uuid(response(signed(body(post("/api/memberships/{id}/extension-requests", membership),
                Map.of("conductSha256", HASH, "duration", "P1M")), student), 201), "id");
        time(Instant.parse("2027-01-05T12:00:00Z"));
        AccessTestDriver.expireDue(context);
        processWork();
        assertThat(access.ownMemberships(student.caller()).getFirst().status()).isEqualTo(MembershipStatus.ENDED);
        assertThat(access.ownRequest(extension, student.caller()).status()).isEqualTo(RequestStatus.PENDING);
        approve(extension, null, 200);
        var created = access.ownMemberships(student.caller()).stream()
                .filter(member -> member.status() == MembershipStatus.PROVISIONING).findFirst().orElseThrow();
        assertThat(created.endsAt()).isEqualTo(Instant.parse("2027-01-31T23:00:00Z"));
        processWork();
        assertThat(UPSTREAM.invitations).isNotEmpty();
    }

    @Test
    void lateExtensionNeedsANewDateOnceItsEndPassedUs5() throws Exception {
        UUID first = request(Map.of("conductSha256", HASH, "endDate", "2026-12-31"));
        approve(first, null, 200);
        processWork();
        join(Instant.parse("2026-12-01T09:00:00Z"));
        UUID membership = access.ownMemberships(student.caller()).getFirst().id();
        UUID extension = uuid(response(signed(body(post("/api/memberships/{id}/extension-requests", membership),
                Map.of("conductSha256", HASH, "endDate", "2027-01-10")), student), 201), "id");
        time(Instant.parse("2027-01-20T12:00:00Z"));
        AccessTestDriver.expireDue(context);
        assertThat(approve(extension, null, 422).path("code").asString()).isEqualTo("end_date_passed");
        approve(extension, "2027-02-15", 200);
    }

    private void join(Instant at) throws Exception {
        time(at);
        UPSTREAM.activeUsers.add("github-8");
        UPSTREAM.joinedTeams.add("alpha-developers/memberships/github-8");
        ProvisioningTestDriver.watch(context);
        applyOutcomes();
    }

    private long taskCount() {
        return sql.sql("SELECT count(*) FROM provisioning_task").query(Long.class).single();
    }

    private UUID request(Map<String, Object> body) throws Exception {
        return uuid(response(signed(body(post("/api/projects/{id}/requests", project), body), student), 201), "id");
    }

    private int requestStatus(Map<String, Object> body) throws Exception {
        return mvc.perform(signed(body(post("/api/projects/{id}/requests", project), body), student)).andReturn()
                .getResponse().getStatus();
    }

    private String requestCode(Map<String, Object> body, int expected) throws Exception {
        return response(signed(body(post("/api/projects/{id}/requests", project), body), student), expected)
                .path("code").asString();
    }

    private JsonNode approve(UUID id, String endDate, int expected) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("pictureConfirmed", true);
        if (endDate != null) {
            body.put("endDate", endDate);
        }
        return response(signed(body(post("/api/requests/{id}/approve", id), body), maintainer), expected);
    }
}
