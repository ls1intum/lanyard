package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;

import de.tum.cit.aet.lanyard.access.internal.AccessTestDriver;
import de.tum.cit.aet.lanyard.platform.MailOutbox;
import de.tum.cit.aet.lanyard.platform.SqlTime;

/** Spec 016: mails through the outbox (REQ-6, MEM-4, REQ-10). */
class NotificationIntegrationTest extends PhaseTwoIntegration {

    private Instant endsAt(UUID membership) {
        return sql.sql("SELECT ends_at FROM membership WHERE id = ?").param(membership).query(Timestamp.class).single()
                .toInstant();
    }

    @Test
    void requestsReachTheMaintainersAndDecisionsThePersonWithoutTheDeciderUs1Us2() throws Exception {
        UUID request = request(student, project);
        assertThat(mails("maintainer@example.test", "New access request for Alpha")).isEqualTo(1);
        // Org admins hear of requests only when the project has no maintainer.
        assertThat(mails("owner@example.test", "New access request")).isZero();
        mvc.perform(signed(body(post("/api/requests/{id}/reject", request), Map.of("comment", "Wrong project")),
                maintainer)).andExpect(status().isOk());
        assertThat(mails("student@example.test", "")).isEqualTo(1);
        String body = sql.sql("SELECT body FROM mail_outbox WHERE recipient_email = 'student@example.test'")
                .query(String.class).single();
        assertThat(body).contains("Wrong project").doesNotContain("maintainer").contains("http");
    }

    @Test
    void nullBodiesAreInvalidInput() throws Exception {
        UUID request = request(student, project);
        for (var call : List.of(post("/api/requests/{id}/approve", request), post("/api/requests/{id}/reject", request),
                put("/api/me/email-settings"))) {
            mvc.perform(signed(call.contentType("application/json").content("null"), maintainer))
                    .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("invalid_input"));
        }
        mvc.perform(
                signed(put("/api/me/email-settings").contentType("application/json").content("{\"NEW_REQUEST\":null}"),
                        maintainer))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void peopleSwitchKindsOffButNeverErrorMailsUs4Fr004() throws Exception {
        mvc.perform(signed(get("/api/me/email-settings"), maintainer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.NEW_REQUEST").value(true)).andExpect(jsonPath("$.ERROR").value(true));
        mvc.perform(signed(body(put("/api/me/email-settings"), Map.of("ERROR", false)), maintainer))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("error_mails_required"));
        mvc.perform(signed(body(put("/api/me/email-settings"), Map.of("NEW_REQUEST", false)), maintainer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.NEW_REQUEST").value(false))
                .andExpect(jsonPath("$.REQUEST_DECIDED").value(true));
        request(student, project);
        assertThat(mails("maintainer@example.test", "")).isZero();
        mvc.perform(signed(body(put("/api/me/email-settings"), Map.of("NEW_REQUEST", true)), maintainer))
                .andExpect(status().isOk());
        request(other, project);
        assertThat(mails("maintainer@example.test", "New access request")).isEqualTo(1);
    }

    @Test
    void remindersGoOncePerOffsetAndAgainAfterAnExtensionUs3Fr003() throws Exception {
        UUID membership = member(student);
        Instant end = endsAt(membership);
        time(end.minus(Duration.ofDays(20)));
        assertThat(AccessTestDriver.remind(context)).isZero();
        time(end.minus(Duration.ofDays(13)));
        assertThat(AccessTestDriver.remind(context)).isEqualTo(1);
        assertThat(AccessTestDriver.remind(context)).isZero();
        assertThat(mails("student@example.test", "ends on")).isEqualTo(1);
        time(end.minus(Duration.ofDays(2)));
        assertThat(AccessTestDriver.remind(context)).isEqualTo(1);
        assertThat(AccessTestDriver.remind(context)).isZero();
        assertThat(mails("student@example.test", "ends on")).isEqualTo(2);
        mvc.perform(signed(body(post("/api/memberships/{id}/extend", membership),
                Map.of("endDate", "2027-05-31", "reason", "Thesis")), maintainer)).andExpect(status().isNoContent());
        time(endsAt(membership).minus(Duration.ofDays(13)));
        assertThat(AccessTestDriver.remind(context)).isEqualTo(1);
        assertThat(mails("student@example.test", "ends on 31 May 2027")).isEqualTo(1);
    }

    @Test
    void theWeeklyDigestListsEndingMembershipsForMaintainersUs3Fr005() throws Exception {
        UUID membership = member(student);
        assertThat(AccessTestDriver.digest(context)).isZero();
        time(endsAt(membership).minus(Duration.ofDays(10)));
        assertThat(AccessTestDriver.digest(context)).isEqualTo(1);
        assertThat(mails("maintainer@example.test", "1 membership ends soon")).isEqualTo(1);
        assertThat(mails("owner@example.test", "ends soon")).isZero();
    }

    @Test
    void anUnacceptedInvitationIsRemindedOnceUs3() throws Exception {
        UPSTREAM.activeUsers.remove("github-8");
        UUID request = request(student, project);
        response(
                signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), maintainer),
                200);
        processWork();
        assertThat(UPSTREAM.invitations).isNotEmpty();
        time(NOW.plus(Duration.ofDays(2)));
        assertThat(AccessTestDriver.remind(context)).isZero();
        time(NOW.plus(Duration.ofDays(3)).plusSeconds(60));
        assertThat(AccessTestDriver.remind(context)).isEqualTo(1);
        assertThat(AccessTestDriver.remind(context)).isZero();
        assertThat(mails("student@example.test", "Accept your GitHub invitation")).isEqualTo(1);
    }

    @Test
    void orgAdminsAndPlatformAdminsHearWhenTheLastMaintainerEndsUs5() throws Exception {
        UUID appointment = sql.sql("SELECT id FROM membership WHERE user_id = ? AND role = 'MAINTAINER'")
                .param(maintainer.id()).query(UUID.class).single();
        Instant later = endsAt(appointment).plusSeconds(1);
        // Only platform admins who signed in recently are contacted.
        sql.sql("UPDATE user_account SET last_sign_in_at = ? WHERE id = ?").params(SqlTime.utc(later), admin.id())
                .update();
        time(later);
        // The nightly owner read keeps the org admins current; the test jumps months ahead.
        catalog.readOwners(org);
        AccessTestDriver.expire(context, appointment);
        assertThat(mails("owner@example.test", "has no active maintainer")).isEqualTo(1);
        assertThat(mails("admin@example.test", "has no active maintainer")).isEqualTo(1);
        // Without a maintainer the org admins decide, so they now get the requests.
        request(student, project);
        assertThat(mails("owner@example.test", "New access request")).isEqualTo(1);
    }

    @Test
    void theOutboxRetriesFailedMailsAndDropsThemAfterADayEdgeCases() throws Exception {
        request(student, project);
        var outbox = context.getBean(MailOutbox.class);
        doThrow(new MailSendException("relay down")).when(mail).send(any());
        assertThat(outbox.deliverDue()).isZero();
        assertThat(count("SELECT count(*) FROM mail_outbox WHERE attempts = 1 AND sent_at IS NULL")).isEqualTo(1);
        // Not due again before the backoff ends.
        assertThat(outbox.deliverDue()).isZero();
        verify(mail, times(1)).send(any());
        time(NOW.plus(Duration.ofHours(25)));
        assertThat(outbox.deliverDue()).isZero();
        assertThat(count("SELECT count(*) FROM mail_outbox WHERE dropped_at IS NOT NULL")).isEqualTo(1);
        doNothing().when(mail).send(any());
        request(other, project);
        assertThat(outbox.deliverDue()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM mail_outbox WHERE sent_at IS NOT NULL")).isEqualTo(1);
        assertThat(outbox.deliverDue()).isZero();
    }
}
