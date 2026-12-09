package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.access.internal.AccessTestDriver;
import de.tum.cit.aet.lanyard.enforcement.internal.EnforcementTestDriver;
import de.tum.cit.aet.lanyard.organization.internal.CatalogTestDriver;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.MailOutbox;
import de.tum.cit.aet.lanyard.platform.SqlTime;

/** Mails are deleted after 30 days, inactive accounts after a year (spec 019). */
class DataRetentionIntegrationTest extends PhaseTwoIntegration {

    private void mail(String subject, Instant created, Instant sent, Instant dropped) {
        sql.sql("""
                INSERT INTO mail_outbox(recipient_name, recipient_email, subject, body, created_at, next_attempt_at,
                    attempts, sent_at, dropped_at) VALUES ('Test', 'test@example.test', ?, 'Body', ?, ?, 0, ?, ?)
                """).params(subject, SqlTime.utc(created), SqlTime.utc(created),
                sent == null ? null : SqlTime.utc(sent), dropped == null ? null : SqlTime.utc(dropped)).update();
    }

    @Test
    void deletesSentAndDroppedMailsAfterThirtyDaysFr001() {
        sql.sql("DELETE FROM mail_outbox").update();
        Instant old = NOW.minus(Duration.ofDays(31));
        mail("old sent", old, old, null);
        mail("old dropped", old, null, old.plus(Duration.ofDays(1)));
        mail("old waiting", old, null, null);
        Instant recent = NOW.minus(Duration.ofDays(29));
        mail("recent sent", recent, recent, null);

        assertThat(context.getBean(MailOutbox.class).purge()).isEqualTo(2);
        assertThat(sql.sql("SELECT subject FROM mail_outbox ORDER BY subject").query(String.class).list())
                .containsExactly("old waiting", "recent sent");
    }

    @Test
    void deletesFailureReportRecipientsAfterThirtyDaysFr001() {
        sql.sql("DELETE FROM failure_recipient").update();
        for (var failed : new Instant[] { NOW.minus(Duration.ofDays(31)), NOW.minus(Duration.ofDays(29)) }) {
            sql.sql("INSERT INTO failure_recipient(task_id, failed_at, recipient) VALUES (?, ?, 'm@example.test')")
                    .params(UUID.randomUUID(), SqlTime.utc(failed)).update();
        }

        assertThat(EnforcementTestDriver.purgeFailureRecipients(context)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM failure_recipient WHERE failed_at > ?",
                SqlTime.utc(NOW.minus(Duration.ofDays(30))))).isEqualTo(1);
    }

    private void exemption(long githubId, Instant endsAt, Instant endedAt) {
        sql.sql("""
                INSERT INTO legacy_exemption(id, organization_id, subject_type, github_id, name, ends_at, reason,
                    created_by, created_at, ended_at) VALUES (?, ?, 'USER', ?, 'Octo', ?, 'Thesis', ?, ?, ?)
                """)
                .params(UUID.randomUUID(), org, githubId, SqlTime.utc(endsAt), admin.id(),
                        SqlTime.utc(NOW.minus(Duration.ofDays(800))), endedAt == null ? null : SqlTime.utc(endedAt))
                .update();
    }

    @Test
    void deletesExemptionsOneYearAfterTheyEndedFr005() {
        sql.sql("DELETE FROM legacy_exemption").update();
        exemption(1, NOW.plus(Duration.ofDays(30)), NOW.minus(Duration.ofDays(367)));
        exemption(2, NOW.plus(Duration.ofDays(30)), NOW.minus(Duration.ofDays(360)));
        exemption(3, NOW.minus(Duration.ofDays(400)), null);
        exemption(4, NOW.plus(Duration.ofDays(30)), null);

        // Ended over a year ago, and expired over a year ago without being ended.
        assertThat(CatalogTestDriver.purgeExemptions(context)).isEqualTo(2);
        assertThat(sql.sql("SELECT github_id FROM legacy_exemption").query(Long.class).list())
                .containsExactlyInAnyOrder(2L, 4L);
    }

    @Test
    void deletesAdminAlertsThirtyDaysAfterSendingFr006() {
        sql.sql("DELETE FROM admin_alert").update();
        for (var alert : new Object[][] { { "old", NOW.minus(Duration.ofDays(31)) },
                { "recent", NOW.minus(Duration.ofDays(29)) }, { "unsent", null } }) {
            sql.sql("INSERT INTO admin_alert(key, subject, body, sent_at) VALUES (?, 'Subject', 'Body', ?)")
                    .params(alert[0], alert[1] == null ? null : SqlTime.utc((Instant) alert[1])).update();
        }

        assertThat(EnforcementTestDriver.purgeAdminAlerts(context)).isEqualTo(1);
        assertThat(sql.sql("SELECT key FROM admin_alert").query(String.class).list())
                .containsExactlyInAnyOrder("recent", "unsent");
    }

    private void event(String action, UUID affected, String subject, String details, Instant at) {
        sql.sql("""
                INSERT INTO audit_event(occurred_at, actor_type, affected_user_id, action, organization_id, subject,
                    details) VALUES (?, 'SYSTEM', ?, ?, ?, ?, ?)
                """).params(SqlTime.utc(at), affected, action, org, subject, details).update();
    }

    private String subjectAndDetails(String action) {
        return sql.sql("SELECT subject || '|' || COALESCE(details, '-') FROM audit_event WHERE action = ?")
                .params(action).query(String.class).single();
    }

    @Test
    void anonymizesGitHubPeopleInAuditEventsAfterOneYearFr007() {
        sql.sql("DELETE FROM audit_event").update();
        Instant old = NOW.minus(Duration.ofDays(367));
        event("COLLABORATOR_REMOVED", null, "USER:9:octo", "run=1 finding=2 kind=COLLABORATOR", old);
        event("EXEMPTION_ADDED", null, "USER:9:Octo Cat", "Thesis until March", old);
        event("ORG_ADMIN_ADDED", null, "octo", "9", old);
        event("ORG_ADMIN_REMOVED", null, "octo", "9", NOW.minus(Duration.ofDays(360)));
        event("TEAM_DELETED", null, "TEAM:4:alpha", "run=1", old);
        event("GITHUB_UNLINKED", student.id(), "USER:9:octo", null, old);

        assertThat(context.getBean(AuditLog.class).anonymizeGitHubPeople()).isEqualTo(3);
        assertThat(subjectAndDetails("COLLABORATOR_REMOVED"))
                .isEqualTo("USER (anonymized)|run=1 finding=2 kind=COLLABORATOR");
        assertThat(subjectAndDetails("EXEMPTION_ADDED")).isEqualTo("USER (anonymized)|-");
        assertThat(subjectAndDetails("ORG_ADMIN_ADDED")).isEqualTo("USER (anonymized)|-");
        // Not a year old, about a team, or about a Lanyard user (deleted with the account).
        assertThat(subjectAndDetails("ORG_ADMIN_REMOVED")).isEqualTo("octo|9");
        assertThat(subjectAndDetails("TEAM_DELETED")).isEqualTo("TEAM:4:alpha|run=1");
        assertThat(subjectAndDetails("GITHUB_UNLINKED")).isEqualTo("USER:9:octo|-");
        // A second run finds nothing left to change.
        assertThat(context.getBean(AuditLog.class).anonymizeGitHubPeople()).isZero();
    }

    @Test
    void deletesAccountsOneYearAfterTheLastAccessEndedFr002ToFr004() throws Exception {
        UUID membership = member(student);
        mvc.perform(signed(post("/api/users/{id}/offboard", student.id()), admin)).andExpect(status().isOk());
        processWork();
        request(other, project);
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE membership_id = ?", membership)).isPositive();
        assertThat(count("SELECT count(*) FROM audit_event WHERE affected_user_id = ?", student.id())).isPositive();
        long aboutMaintainer = count("SELECT count(*) FROM audit_event WHERE affected_user_id = ?", maintainer.id());
        long byAdmin = count("SELECT count(*) FROM audit_event WHERE actor_id = ? AND affected_user_id <> ?",
                admin.id(), admin.id());
        assertThat(byAdmin).isPositive();

        // A day short of a year: nothing goes.
        time(NOW.plus(Duration.ofDays(364)));
        assertThat(AccessTestDriver.deleteInactiveAccounts(context)).isZero();

        time(NOW.plus(Duration.ofDays(366)));
        // Gone: the offboarded student, and the admin and owner, who have not signed in for a year.
        // Kept: the maintainer's appointment and the other student's request are still open.
        assertThat(AccessTestDriver.deleteInactiveAccounts(context)).isEqualTo(3);
        assertThat(sql.sql("SELECT id FROM user_account").query(UUID.class).list())
                .containsExactlyInAnyOrder(maintainer.id(), other.id());

        assertThat(count("SELECT count(*) FROM linked_account WHERE github_id IN (0, 5, 8)")).isZero();
        assertThat(count("SELECT count(*) FROM membership WHERE user_id = ?", student.id())).isZero();
        assertThat(count("SELECT count(*) FROM access_grant WHERE user_id = ?", student.id())).isZero();
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE membership_id = ?", membership)).isZero();
        assertThat(count("SELECT count(*) FROM audit_event WHERE ? IN (actor_id, affected_user_id)", student.id()))
                .isZero();
        // Events about people who stay are kept, without the deleted actor.
        assertThat(count("SELECT count(*) FROM audit_event WHERE actor_id = ?", admin.id())).isZero();
        assertThat(count("SELECT count(*) FROM audit_event WHERE affected_user_id = ?", maintainer.id()))
                .isEqualTo(aboutMaintainer);
        assertThat(count("SELECT count(*) FROM membership WHERE user_id = ?", maintainer.id())).isPositive();
        assertThat(count("SELECT count(*) FROM access_grant WHERE user_id = ? AND status = 'PENDING'", other.id()))
                .isEqualTo(1);

        // A second run finds nothing more.
        assertThat(AccessTestDriver.deleteInactiveAccounts(context)).isZero();
    }
}
