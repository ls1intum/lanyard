package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import de.tum.cit.aet.lanyard.provisioning.internal.ProvisioningTestDriver;

class RequestsIntegrationTest extends ServerIntegration {

    private Person admin;

    private Person maintainer;

    private Person student;

    private UUID project;

    @BeforeEach
    void projectWithMaintainer() throws Exception {
        admin = person("admin", 0, true, false);
        maintainer = person("maintainer", 7, false, true);
        student = person("student", 8, false, true);
        project = project(linkAndVerify(admin), "Alpha", admin);
        UPSTREAM.activeUsers.add("github-7");
        access.appoint(project, maintainer.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        processWork();
    }

    @Test
    void checksSetupConductOwnershipAndDuplicateRequests() throws Exception {
        var unlinked = person("unlinked", 0, false, false);
        var noPicture = person("no-picture", 9, false, false);
        assertThat(refusal(unlinked, HASH)).isEqualTo("github_not_linked");
        assertThat(refusal(noPicture, HASH)).isEqualTo("picture_not_confirmed");
        assertThat(refusal(maintainer, HASH)).isEqualTo("already_maintainer");
        mvc.perform(signed(get("/api/conduct"), student)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("conduct_unavailable"));
        conduct();
        assertThat(refusal(student, "b".repeat(64))).isEqualTo("conduct_changed");
        mvc.perform(signed(
                body(post("/api/projects/{id}/requests", project), Map.of("conductSha256", HASH, "period", "P1M")),
                student)).andExpect(status().isUnprocessableContent());
        var request = create();
        assertThat(refusal(student, HASH)).isEqualTo("request_open");
        mvc.perform(signed(get("/api/requests/{id}", request), maintainer)).andExpect(status().isNotFound());
        mvc.perform(signed(get("/api/requests/{id}", request), student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("12 months from the day you join the team on GitHub"))
                .andExpect(jsonPath("$.decidedBy").doesNotExist());
        mvc.perform(signed(get("/api/projects/{id}/requests", project), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].requester.githubId").value("8"));
        mvc.perform(signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), admin))
                .andExpect(status().isForbidden());
        mvc.perform(
                signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), student))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("own_request"));
        mvc.perform(signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", false)),
                maintainer)).andExpect(status().isUnprocessableContent());
    }

    @Test
    void approvesOnlyOnceAndStartsDurationOnJoiningThroughGithubSc004() throws Exception {
        conduct();
        UUID id = create();
        try (var work = Executors.newFixedThreadPool(2)) {
            var first = work.submit(() -> approveStatus(id));
            var second = work.submit(() -> approveStatus(id));
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        }
        processWork();
        assertThat(UPSTREAM.invitations).hasSize(1);
        var invite = UPSTREAM.invitations.values().iterator().next();
        assertThat(invite.path("invitee_id").asLong()).isEqualTo(8);
        assertThat(invite.path("role").asString()).isEqualTo("direct_member");
        assertThat(invite.path("team_ids").path(0).asLong()).isPositive();
        mvc.perform(signed(get("/api/me/memberships"), student)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].github.state").value("INVITATION_SENT"))
                .andExpect(jsonPath("$[0].endsAt").doesNotExist());
        // SC-004 as changed by spec 008 FR-004: joining on 2027-01-15 10:00 (Europe/Berlin) ends access at the end of
        // 2028-01-15.
        Instant join = Instant.parse("2027-01-15T09:00:00Z");
        time(join);
        UPSTREAM.activeUsers.add("github-8");
        UPSTREAM.joinedTeams.add("alpha-developers/memberships/github-8");
        ProvisioningTestDriver.watch(context);
        applyOutcomes();
        var member = access.ownMemberships(student.caller()).getFirst();
        assertThat(member.status()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(member.startsAt()).isEqualTo(join);
        assertThat(member.endsAt()).isEqualTo(Instant.parse("2028-01-15T23:00:00Z"));
        assertThat(refusal(student, HASH)).isEqualTo("already_member");
    }

    @Test
    void rejectionRequiresCommentAndHidesDeciderAndExpiredInviteCanBeRequestedAgain() throws Exception {
        conduct();
        UUID first = create();
        mvc.perform(signed(body(post("/api/requests/{id}/reject", first), Map.of("comment", " ")), maintainer))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(signed(
                body(post("/api/requests/{id}/reject", first), Map.of("comment", "Discuss this with your supervisor.")),
                maintainer)).andExpect(status().isOk());
        mvc.perform(signed(get("/api/requests/{id}", first), student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectionComment").value("Discuss this with your supervisor."))
                .andExpect(jsonPath("$.decidedBy").doesNotExist());
        UUID second = create();
        assertThat(approveStatus(second)).isEqualTo(200);
        processWork();
        UPSTREAM.failedInvitations.addAll(UPSTREAM.invitations.keySet());
        UPSTREAM.invitations.clear();
        ProvisioningTestDriver.watch(context);
        applyOutcomes();
        assertThat(access.ownMemberships(student.caller()).getFirst().endReason())
                .isEqualTo(EndReason.INVITATION_EXPIRED);
        assertThat(create()).isNotEqualTo(second);
    }

    private String refusal(Person requester, String hash) throws Exception {
        return response(signed(
                body(post("/api/projects/{id}/requests", project), Map.of("conductSha256", hash, "duration", "P12M")),
                requester), 409).path("code").asString();
    }

    private UUID create() throws Exception {
        return uuid(response(signed(
                body(post("/api/projects/{id}/requests", project), Map.of("conductSha256", HASH, "duration", "P12M")),
                student), 201), "id");
    }

    private int approveStatus(UUID id) throws Exception {
        return mvc.perform(
                signed(body(post("/api/requests/{id}/approve", id), Map.of("pictureConfirmed", true)), maintainer))
                .andReturn().getResponse().getStatus();
    }
}
