package de.tum.cit.aet.lanyard;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.NotOpenBecause;
import de.tum.cit.aet.lanyard.access.internal.AccessTestDriver;
import de.tum.cit.aet.lanyard.enforcement.internal.EnforcementTestDriver;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.SqlTime;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;

class ExpiryIntegrationTest extends ServerIntegration {

    @Test
    void expiresBothRolesAndWaitsForLastMembershipBeforeLeavingOrganization() throws Exception {
        var admin = person("admin", 0, true, false);
        var member = person("member", 8, false, true);
        var maintainer = person("maintainer", 7, false, true);
        var future = person("future", 0, false, false);
        UUID org = linkAndVerify(admin);
        UUID first = project(org, "First", admin);
        UUID second = project(org, "Second", admin);
        UPSTREAM.activeUsers.addAll(List.of("github-7", "github-8"));
        access.appoint(first, maintainer.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        access.appoint(second, member.tumId(), LocalDate.parse("2026-12-01"), admin.caller());
        access.appoint(second, future.tumId(), LocalDate.parse("2026-11-30"), admin.caller());
        processWork();
        conduct();
        UUID request = access.request(first, HASH, member.caller()).id();
        access.approve(request, true, maintainer.caller());
        processWork();
        var memberships = access.ownMemberships(member.caller());
        var developer = memberships.stream().filter(item -> item.projectId().equals(first)).findFirst().orElseThrow();
        var maint = memberships.stream().filter(item -> item.projectId().equals(second)).findFirst().orElseThrow();
        time(Instant.parse("2026-12-02T12:00:00Z"));
        AccessTestDriver.expire(context, access.ownMemberships(future.caller()).getFirst().id());
        AccessTestDriver.expire(context, maint.id());
        AccessTestDriver.expire(context, maint.id());
        assertThat(access.openState(second, true).notOpenBecause()).contains(NotOpenBecause.NO_MAINTAINER);
        assertThat(countExit()).isZero();
        processWork();
        assertThat(UPSTREAM.activeUsers).contains("github-8");
        Instant afterExpiry = developer.endsAt().plusSeconds(1);
        time(afterExpiry);
        sql.sql("UPDATE user_account SET last_sign_in_at = ? WHERE id = ?").params(SqlTime.utc(afterExpiry), admin.id())
                .update();
        AccessTestDriver.expire(context, developer.id());
        assertThat(countExit()).isEqualTo(1);
        UPSTREAM.owners.add("github-8");
        processWork();
        assertThat(UPSTREAM.calls.stream().filter(
                call -> call.method().equals("DELETE") && call.uri().equals("/orgs/sandbox/memberships/github-8")))
                .isEmpty();
        assertThat(
                sql.sql("SELECT details FROM audit_event WHERE action = 'MEMBERSHIP_ENDED' AND actor_type = 'SYSTEM'")
                        .query(String.class).list())
                .containsExactly("EXPIRED", "EXPIRED", "EXPIRED");
        EnforcementTestDriver.alerts(context);
        EnforcementTestDriver.alerts(context);
        var message = ArgumentCaptor.forClass(Notifier.Message.class);
        verify(mail, times(2)).send(message.capture());
        assertThat(message.getAllValues()).anyMatch(item -> item.subject().contains("owner of sandbox"))
                .anyMatch(item -> item.subject().contains("code of conduct"));
    }

    @Test
    void endingOneMembershipKeepsTheInvitationAnotherMembershipReliesOnFr012Fr024() throws Exception {
        var admin = person("admin", 0, true, false);
        var member = person("member", 8, false, true);
        UUID org = linkAndVerify(admin);
        UUID first = project(org, "First", admin);
        UUID second = project(org, "Second", admin);
        processWork();
        access.appoint(first, member.tumId(), LocalDate.parse("2026-12-01"), admin.caller());
        access.appoint(second, member.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        processWork();
        var firstTeam = catalog.target(first, de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role.MAINTAINER)
                .orElseThrow().team();
        var secondTeam = catalog.target(second, de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role.MAINTAINER)
                .orElseThrow().team();
        assertThat(UPSTREAM.invitations).hasSize(1);
        long invitation = UPSTREAM.invitations.keySet().iterator().next();
        assertThat(UPSTREAM.invitations.get(invitation).path("team_ids").valueStream().map(node -> node.asLong()))
                .containsExactly(firstTeam.id());
        var memberships = access.ownMemberships(member.caller());
        var ending = memberships.stream().filter(item -> item.projectId().equals(first)).findFirst().orElseThrow();
        var staying = memberships.stream().filter(item -> item.projectId().equals(second)).findFirst().orElseThrow();
        assertThat(List.of(ending.status(), staying.status())).containsOnly(MembershipStatus.PROVISIONING);

        time(Instant.parse("2026-12-02T12:00:00Z"));
        AccessTestDriver.expire(context, ending.id());
        processWork();
        assertThat(UPSTREAM.calls).noneMatch(
                call -> call.method().equals("DELETE") && call.uri().equals("/orgs/sandbox/invitations/" + invitation));
        assertThat(UPSTREAM.invitations).containsKey(invitation);
        assertThat(UPSTREAM.invitations.get(invitation).path("team_ids").isEmpty()).isTrue();
        assertThat(countExit()).isZero();

        UPSTREAM.invitations.remove(invitation);
        UPSTREAM.activeUsers.add("github-8");
        de.tum.cit.aet.lanyard.provisioning.internal.ProvisioningTestDriver.watch(context);
        applyOutcomes();
        assertThat(access.ownMemberships(member.caller()).stream().filter(item -> item.projectId().equals(second))
                .findFirst().orElseThrow().status()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(UPSTREAM.joinedTeams).contains(secondTeam.slug() + "/memberships/github-8")
                .doesNotContain(firstTeam.slug() + "/memberships/github-8");
    }

    @Test
    void reportsFailuresOnceToEachRecipientAndReportsAgainAfterRequeue() throws Exception {
        var admin = person("admin", 0, true, false);
        var maintainer = person("maintainer", 7, false, true);
        UUID orgId = linkAndVerify(admin);
        UUID project = project(orgId, "Alpha", admin);
        UPSTREAM.activeUsers.add("github-7");
        access.appoint(project, maintainer.tumId(), LocalDate.parse("2027-02-01"), admin.caller());
        processWork();
        UUID id = tasks.queue(TaskRequests.removeOrg(project, catalog.githubOrg(orgId), new User(8, "github-8")));
        markFailed(id, NOW, "RETRIES_EXHAUSTED");
        EnforcementTestDriver.failures(context);
        EnforcementTestDriver.failures(context);
        var message = ArgumentCaptor.forClass(Notifier.Message.class);
        verify(mail, times(2)).send(message.capture());
        assertThat(message.getAllValues().stream().flatMap(item -> item.recipients().stream())
                .map(Notifier.Recipient::email))
                .containsExactlyInAnyOrder("admin@example.test", "maintainer@example.test");
        assertThat(message.getAllValues()).allSatisfy(
                item -> assertThat(item.body()).contains("Alpha", "sandbox", "github-8", "GitHub answered HTTP 503")
                        .doesNotContain("installation-token", "private-key"));
        Instant nextDay = NOW.plus(Duration.ofDays(1));
        time(nextDay);
        assertThat(tasks.requeueFailed(nextDay)).isEqualTo(1);
        assertThat(tasks.requeueFailed(nextDay)).isZero();
        markFailed(id, nextDay, "RETRIES_EXHAUSTED");
        assertThat(tasks.requeueFailed(nextDay)).isZero();
        EnforcementTestDriver.failures(context);
        verify(mail, times(3)).send(any());
        assertThat(tasks.unreportedFailures(10)).isEmpty();
    }

    @Test
    void catchesUpMoreThanOneBatchAfterDowntimeAndKeepsExpiryDuringOutage() throws Exception {
        var admin = person("admin", 0, true, false);
        UUID orgId = linkAndVerify(admin);
        UUID project = project(orgId, "Alpha", admin);
        processWork();
        var org = catalog.githubOrg(orgId);
        var team = catalog.target(project, de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role.MAINTAINER)
                .orElseThrow().team();
        for (int i = 0; i < 101; i++) {
            long githubId = 1000L + i;
            Person person = person("member-" + i, githubId, false, true);
            access.appoint(project, person.tumId(), LocalDate.parse("2026-12-01"), admin.caller());
            UUID member = access.ownMemberships(person.caller()).getFirst().id();
            var user = new User(githubId, "github-" + githubId);
            assertThat(tasks.queue(TaskRequests.member(Type.ADD_MEMBER, project, member, org, team, user, null)))
                    .isEqualTo(tasks.tasksOf(member).getFirst().id());
        }
        UPSTREAM.outage = true;
        time(Instant.parse("2026-12-02T12:00:00Z"));
        AccessTestDriver.expireDue(context);
        AccessTestDriver.expireDue(context);
        assertThat(sql.sql("SELECT count(*) FROM membership WHERE status = 'ENDED' AND end_reason = 'EXPIRED'")
                .query(Long.class).single()).isEqualTo(101);
        assertThat(sql.sql("SELECT count(*) FROM provisioning_task WHERE type = 'ADD_MEMBER' AND outcome = 'CANCELLED'")
                .query(Long.class).single()).isEqualTo(101);
        assertThat(countExit()).isEqualTo(101);
        assertThat(
                sql.sql("SELECT count(*) FROM job_run WHERE name = 'expiry' AND succeeded").query(Long.class).single())
                .isEqualTo(2);
        processWork();
        assertThat(sql.sql("SELECT count(*) FROM provisioning_task WHERE type = 'REMOVE_FROM_ORG' AND attempts = 1")
                .query(Long.class).single()).isPositive();
        UPSTREAM.outage = false;
        time(Instant.parse("2026-12-02T18:00:00Z"));
        for (int i = 0; i < 3; i++) {
            processWork();
        }
        assertThat(sql.sql("SELECT count(*) FROM provisioning_task WHERE type = 'REMOVE_FROM_ORG' AND status = 'DONE'")
                .query(Long.class).single()).isEqualTo(101);
    }

    private void markFailed(UUID task, Instant when, String kind) {
        sql.sql("""
                UPDATE provisioning_task SET status='FAILED',last_error='GitHub answered HTTP 503',
                    failure_kind=?,outcome_at=?,last_reported_at=NULL WHERE id=?
                """).params(kind, SqlTime.utc(when), task).update();
    }

    private long countExit() {
        return sql.sql("SELECT count(*) FROM provisioning_task WHERE type = 'REMOVE_FROM_ORG'").query(Long.class)
                .single();
    }
}
