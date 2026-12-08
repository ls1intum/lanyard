package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.JsonNode;

import de.tum.cit.aet.lanyard.enforcement.internal.EnforcementTestDriver;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.SqlTime;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;

/** Spec 010: dry runs, the switch to enforcing, what an enforcing run removes, and exemptions. */
class EnforcementIntegrationTest extends ServerIntegration {

    private Person admin;

    private Person owner;

    private UUID org;

    private UUID project;

    @BeforeEach
    void orgWithProject() throws Exception {
        admin = person("admin", 0, true, false);
        owner = person("owner", 5, false, true);
        var maintainer = person("maintainer", 7, false, true);
        UPSTREAM.owners.add("github-5");
        UPSTREAM.activeUsers.add("github-7");
        org = linkAndVerify(admin);
        project = project(org, "Alpha", admin);
        processWork();
        access.appoint(project, maintainer.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        processWork();
    }

    /** Someone made changes on GitHub by hand. */
    private void unknownAccess() {
        long old = UPSTREAM.unknownTeam("old-team", null);
        UPSTREAM.unknownTeam("old-child", old);
        role("sandbox/second", "old-team", "admin");
        collaborator("sandbox/first", "github-30", "write");
        collaborator("sandbox/first", "github-5", "admin");
        collaborator("sandbox/second", "github-32", "write");
        UPSTREAM.outsideCollaborators.add("github-32");
        UPSTREAM.repoInvitations.computeIfAbsent("sandbox/second", ignored -> new ConcurrentHashMap<>()).put(900L,
                "github-31");
    }

    @Test
    void dryRunReportsEverythingAndChangesNothingUs1Sc001() throws Exception {
        unknownAccess();
        long tasksBefore = taskCount();
        int calls = UPSTREAM.calls.size();
        var run = start(true, admin, 202);
        assertThat(run.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(run.path("dryRun").asBoolean()).isTrue();
        assertThat(UPSTREAM.calls.subList(calls, UPSTREAM.calls.size()))
                .allMatch(call -> call.method().equals("GET") || call.uri().endsWith("/access_tokens"));
        assertThat(taskCount()).isEqualTo(tasksBefore);
        var findings = findings(uuid(run, "id"), owner);
        assertThat(findings.getFirst().path("plannedAction").asString()).isEqualTo("DELETE_TEAM");
        assertThat(findings).allMatch(finding -> finding.path("action").asString().equals("REPORTED"));
        assertThat(summary(findings))
                .contains("UNKNOWN_TEAM:old-team:DELETE_TEAM", "UNKNOWN_TEAM:old-child:DELETE_TEAM",
                        "UNMANAGED_COLLABORATOR:github-30:REMOVE_COLLABORATOR",
                        "OUTSIDE_COLLABORATOR:github-32:REMOVE_OUTSIDE_COLLABORATOR",
                        "UNMANAGED_INVITATION:github-31:CANCEL_REPO_INVITATION", "ORG_OWNER:github-5:NONE")
                .doesNotContain("UNMANAGED_COLLABORATOR:github-5:REMOVE_COLLABORATOR",
                        "UNMANAGED_COLLABORATOR:github-32:REMOVE_COLLABORATOR");
        assertThat(sql.sql("SELECT enforcement_mode FROM github_org").query(String.class).single())
                .isEqualTo("DRY_RUN");
        mvc.perform(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", false)), owner))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("dry_run_mode"));
        mvc.perform(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", false)), admin))
                .andExpect(status().isForbidden());
        mvc.perform(signed(get("/api/organizations/{id}/reconciliation-runs", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].counts['UNKNOWN_TEAM:REPORTED']").value(2));
    }

    @Test
    void switchingOnNeedsARecentDryRunWithoutBasePermissionUs2() throws Exception {
        mode("ENFORCING", false, admin, 403);
        assertThat(mode("ENFORCING", false, owner, 409).path("code").asString()).isEqualTo("dry_run_required");
        UPSTREAM.activeUsers.add("github-40");
        UPSTREAM.basePermission = "read";
        start(true, owner, 202);
        assertThat(mode("ENFORCING", false, owner, 409).path("code").asString()).isEqualTo("base_permission");
        UPSTREAM.basePermission = null;
        unknownAccess();
        start(true, owner, 202);
        var preview = mode("ENFORCING", true, owner, 200);
        assertThat(preview.path("applied").asBoolean()).isFalse();
        assertThat(preview.path("teamsToDelete").asInt()).isEqualTo(2);
        assertThat(preview.path("peopleToRemove").asInt()).isEqualTo(2);
        assertThat(sql.sql("SELECT enforcement_mode FROM github_org").query(String.class).single())
                .isEqualTo("DRY_RUN");
        mode("ENFORCING", false, owner, 200);
        assertThat(sql.sql("SELECT count(*) FROM audit_event WHERE action = 'ENFORCEMENT_MODE_CHANGED'")
                .query(Long.class).single()).isEqualTo(1);
        // Back to dry run cancels the enforcement tasks that have not started (US2.6).
        start(false, owner, 202);
        assertThat(openEnforcementTasks()).isPositive();
        mode("DRY_RUN", false, owner, 200);
        assertThat(openEnforcementTasks()).isZero();
    }

    @Test
    void enforcingRunLeavesOnlyProjectTeamsOwnersAndExemptionsUs3Us4Us5Sc002Sc003() throws Exception {
        unknownAccess();
        long keep = UPSTREAM.unknownTeam("keep-team", null);
        role("sandbox/first", "keep-team", "push");
        collaborator("sandbox/first", "github-34", "write");
        role("sandbox/first", "alpha-developers", "admin");
        role("sandbox/second", "alpha-developers", "push");
        UPSTREAM.joinedTeams.add("alpha-developers/memberships/github-33");
        exemption("TEAM", keep, "keep-team", 201);
        exemption("USER", 34, "github-34", 201);
        start(true, owner, 202);
        mode("ENFORCING", false, owner, 200);
        var run = start(false, owner, 202);
        var findings = findings(uuid(run, "id"), owner);
        assertThat(summary(findings)).contains("UNKNOWN_TEAM:keep-team:DELETE_TEAM",
                "UNMANAGED_COLLABORATOR:github-34:REMOVE_COLLABORATOR",
                "TEAM_DRIFT:alpha-developers:SET_TEAM_REPO_ROLE",
                "UNMANAGED_TEAM_ACCESS:alpha-developers:REMOVE_TEAM_REPO", "TEAM_DRIFT:github-33:REMOVE_MEMBER");
        assertThat(findings).filteredOn(finding -> finding.path("subjectName").asString().equals("keep-team"))
                .allMatch(finding -> finding.path("action").asString().equals("EXEMPTED"));
        assertThat(findings).filteredOn(finding -> finding.path("subjectName").asString().equals("old-child"))
                .allMatch(finding -> finding.path("action").asString().equals("REMOVED"));
        processWork();
        assertThat(UPSTREAM.teams.keySet()).containsExactlyInAnyOrder("alpha-developers", "alpha-maintainers",
                "keep-team");
        assertThat(UPSTREAM.collaborators.get("sandbox/first")).containsOnlyKeys("github-5", "github-34");
        assertThat(UPSTREAM.outsideCollaborators).isEmpty();
        assertThat(UPSTREAM.repoInvitations.get("sandbox/second")).isEmpty();
        assertThat(UPSTREAM.repoTeams.get("sandbox/first")).containsEntry("alpha-developers", "push");
        assertThat(UPSTREAM.repoTeams.get("sandbox/second")).isEmpty();
        assertThat(UPSTREAM.joinedTeams).doesNotContain("alpha-developers/memberships/github-33");
        assertThat(UPSTREAM.owners).contains("github-5");
        // SC-005: the child team that GitHub deletes with its parent is audited as well.
        assertThat(sql.sql("SELECT count(*) FROM audit_event WHERE action = 'TEAM_DELETED' AND details LIKE 'run=%'")
                .query(Long.class).single()).isEqualTo(2);
        // SC-002: afterwards, a dry run reports nothing but owners, exemptions and members without a project.
        var after = findings(uuid(start(true, owner, 202), "id"), owner);
        assertThat(after).allMatch(finding -> !finding.path("action").asString().equals("REPORTED")
                || finding.path("plannedAction").asString().equals("NONE"));
    }

    @Test
    void everyMissingMemberOfOneTeamIsAddedBackEachTimeFr007Fr009() throws Exception {
        var second = person("second", 8, false, true);
        UPSTREAM.activeUsers.add("github-8");
        access.appoint(project, second.tumId(), LocalDate.parse("2027-03-10"), admin.caller());
        processWork();
        assertThat(UPSTREAM.joinedTeams).contains("alpha-maintainers/memberships/github-7",
                "alpha-maintainers/memberships/github-8");
        start(true, owner, 202);
        mode("ENFORCING", false, owner, 200);
        UPSTREAM.joinedTeams.remove("alpha-maintainers/memberships/github-7");
        UPSTREAM.joinedTeams.remove("alpha-maintainers/memberships/github-8");
        var findings = findings(uuid(start(false, owner, 202), "id"), owner);
        assertThat(findings).filteredOn(finding -> finding.path("plannedAction").asString().equals("ADD_MEMBER"))
                .extracting(finding -> finding.path("subjectName").asString())
                .containsExactlyInAnyOrder("github-7", "github-8");
        processWork();
        assertThat(UPSTREAM.joinedTeams).contains("alpha-maintainers/memberships/github-7",
                "alpha-maintainers/memberships/github-8");
        // The same person drifts again after the first correction was done.
        UPSTREAM.joinedTeams.remove("alpha-maintainers/memberships/github-8");
        start(false, owner, 202);
        processWork();
        assertThat(UPSTREAM.joinedTeams).contains("alpha-maintainers/memberships/github-8");
    }

    /** FR-013 edge case: GitHub would delete an exempted child with its unknown parent, so the parent stays. */
    @Test
    void anExemptedChildKeepsItsUnknownParentWhileOtherUnknownTeamsGoFr013() throws Exception {
        long parent = UPSTREAM.unknownTeam("legacy-parent", null);
        long child = UPSTREAM.unknownTeam("legacy-child", parent);
        UPSTREAM.unknownTeam("legacy-sibling", parent);
        UPSTREAM.unknownTeam("unrelated", null);
        role("sandbox/first", "legacy-parent", "push");
        exemption("TEAM", child, "legacy-child", 201);
        var dry = findings(uuid(start(true, owner, 202), "id"), owner);
        assertThat(summary(dry)).contains("UNKNOWN_TEAM:legacy-parent:NONE", "UNKNOWN_TEAM:legacy-child:DELETE_TEAM",
                "UNKNOWN_TEAM:legacy-sibling:DELETE_TEAM", "UNKNOWN_TEAM:unrelated:DELETE_TEAM");
        assertThat(dry).filteredOn(finding -> finding.path("subjectName").asString().equals("legacy-child"))
                .allMatch(finding -> finding.path("action").asString().equals("EXEMPTED"));
        assertThat(dry)
                .filteredOn(finding -> finding.path("kind").asString().equals("UNMANAGED_TEAM_ACCESS")
                        && finding.path("subjectName").asString().equals("legacy-parent"))
                .singleElement()
                .satisfies(finding -> assertThat(finding.path("action").asString()).isEqualTo("EXEMPTED"));
        mode("ENFORCING", false, owner, 200);
        start(false, owner, 202);
        processWork();
        // The sibling is deleted on its own, because its parent stays.
        assertThat(UPSTREAM.teams.keySet()).contains("legacy-parent", "legacy-child").doesNotContain("legacy-sibling",
                "unrelated");
        assertThat(UPSTREAM.repoTeams.get("sandbox/first")).containsEntry("legacy-parent", "push");
    }

    @Test
    void knownTeamWithAParentFailsTheRunFr012() throws Exception {
        long parent = UPSTREAM.unknownTeam("umbrella", null);
        UPSTREAM.teamParents.put("alpha-developers", parent);
        var run = start(true, owner, 202);
        assertThat(run.path("status").asString()).isEqualTo("FAILED");
        assertThat(findings(uuid(run, "id"), owner)).isEmpty();
    }

    @Test
    void failedReadFailsTheRunWithoutFindingsUs1() throws Exception {
        UPSTREAM.outage = true;
        var run = start(true, owner, 202);
        UPSTREAM.outage = false;
        assertThat(run.path("status").asString()).isEqualTo("FAILED");
        assertThat(sql.sql("SELECT count(*) FROM admin_alert").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void exemptionsAndTheResourceSwitchUs5() throws Exception {
        exemption("USER", 34, "github-34", 201);
        mvc.perform(signed(body(post("/api/organizations/{id}/legacy-exemptions", org),
                exemptionBody("USER", 35, "github-35", "2027-11-29")), owner))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(signed(body(post("/api/organizations/{id}/legacy-exemptions", org),
                exemptionBody("USER", 35, "github-35", "2027-03-31")), admin)).andExpect(status().isForbidden());
        var list = response(signed(get("/api/organizations/{id}/legacy-exemptions", org), admin), 200);
        assertThat(list.path(0).path("endsOn").asString()).isEqualTo("2027-03-31");
        assertThat(list.path(0).path("active").asBoolean()).isTrue();
        UUID id = uuid(list.path(0), "id");
        mvc.perform(signed(body(put("/api/legacy-exemptions/{id}", id), Map.of("endsOn", "2026-12-10")), owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.endingSoon").value(true));
        mvc.perform(signed(delete("/api/legacy-exemptions/{id}", id), owner)).andExpect(status().isNoContent());
        mvc.perform(signed(body(put("/api/resources/{id}/reconcile", project), Map.of("enabled", false)), admin))
                .andExpect(status().isForbidden());
        mvc.perform(signed(body(put("/api/resources/{id}/reconcile", project), Map.of("enabled", false)), owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        role("sandbox/first", "alpha-developers", "admin");
        var findings = findings(uuid(start(true, owner, 202), "id"), owner);
        assertThat(findings).filteredOn(finding -> finding.path("kind").asString().equals("TEAM_DRIFT")).isNotEmpty()
                .allMatch(finding -> finding.path("action").asString().equals("EXEMPTED"));
        assertThat(sql.sql("SELECT count(*) FROM audit_event WHERE action IN ('EXEMPTION_ADDED', 'EXEMPTION_CHANGED', "
                + "'EXEMPTION_ENDED', 'RESOURCE_CHECK_CHANGED')").query(Long.class).single()).isEqualTo(4);
    }

    @Test
    void anEndedExemptionMakesRoomForANewOneUs5() throws Exception {
        exemption("USER", 34, "github-34", 201);
        exemption("USER", 34, "github-34", 409);
        // US5.3: after its last day the exemption counts as ended, so it no longer blocks a new one.
        time(Instant.parse("2027-04-02T10:00:00Z"));
        catalog.readOwners(org);
        response(signed(body(post("/api/organizations/{id}/legacy-exemptions", org),
                exemptionBody("USER", 34, "github-34", "2027-06-30")), owner), 201);
        assertThat(
                sql.sql("SELECT count(*) FROM legacy_exemption WHERE ended_at IS NOT NULL").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void aFailedEnforcementChangeIsMailedToTheOrgAdminsToo() throws Exception {
        var team = new ProvisioningCommands.Team(77L, "idp-team", null);
        UUID id = tasks.queue(TaskRequests.enforcement(ProvisioningCommands.Type.DELETE_TEAM, catalog.githubOrg(org),
                team, null, null, null, null));
        sql.sql("""
                UPDATE provisioning_task SET status='FAILED',last_error='GitHub answered HTTP 403',
                    failure_kind='PERMANENT',outcome_at=?,last_reported_at=NULL WHERE id=?
                """).params(SqlTime.utc(NOW), id).update();
        EnforcementTestDriver.failures(context);
        var message = ArgumentCaptor.forClass(Notifier.Message.class);
        verify(mail, atLeastOnce()).send(message.capture());
        assertThat(message.getAllValues().stream().flatMap(item -> item.recipients().stream())
                .map(Notifier.Recipient::email)).contains("admin@example.test", "owner@example.test");
    }

    @Test
    void purgesRunsAfter90DaysButKeepsTheLatestDryRun() throws Exception {
        UPSTREAM.unknownTeam("old-team", null);
        start(true, owner, 202);
        start(true, owner, 202);
        time(NOW.plus(Duration.ofDays(91)));
        assertThat(EnforcementTestDriver.purgeRuns(context)).isEqualTo(1);
        assertThat(sql.sql("SELECT count(*) FROM reconciliation_run").query(Long.class).single()).isEqualTo(1);
        assertThat(sql.sql("SELECT count(*) FROM reconciliation_finding").query(Long.class).single()).isPositive();
    }

    private static void role(String repo, String team, String permission) {
        UPSTREAM.repoTeams.computeIfAbsent(repo, ignored -> new ConcurrentHashMap<>()).put(team, permission);
    }

    private static void collaborator(String repo, String login, String role) {
        UPSTREAM.collaborators.computeIfAbsent(repo, ignored -> new ConcurrentHashMap<>()).put(login, role);
    }

    private void exemption(String type, long githubId, String name, int expected) throws Exception {
        response(signed(body(post("/api/organizations/{id}/legacy-exemptions", org),
                exemptionBody(type, githubId, name, "2027-03-31")), owner), expected);
    }

    private static Map<String, Object> exemptionBody(String type, long githubId, String name, String endsOn) {
        return Map.of("subjectType", type, "githubId", githubId, "name", name, "endsOn", endsOn, "reason",
                "Legacy course team");
    }

    private JsonNode start(boolean dryRun, Person who, int expected) throws Exception {
        var started = response(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", dryRun)), who),
                expected);
        return response(signed(get("/api/reconciliation-runs/{id}", uuid(started, "id")), who), 200);
    }

    private JsonNode mode(String mode, boolean preview, Person who, int expected) throws Exception {
        return response(
                signed(body(put("/api/organizations/{id}/enforcement", org), Map.of("mode", mode, "preview", preview)),
                        who),
                expected);
    }

    private List<JsonNode> findings(UUID run, Person who) throws Exception {
        var list = new ArrayList<JsonNode>();
        response(signed(get("/api/reconciliation-runs/{id}/findings", run), who), 200).forEach(list::add);
        return list;
    }

    private static List<String> summary(List<JsonNode> findings) {
        return findings.stream().map(finding -> finding.path("kind").asString() + ":"
                + finding.path("subjectName").asString() + ":" + finding.path("plannedAction").asString()).toList();
    }

    private long taskCount() {
        return sql.sql("SELECT count(*) FROM provisioning_task").query(Long.class).single();
    }

    private long openEnforcementTasks() {
        return sql.sql("SELECT count(*) FROM provisioning_task WHERE dedupe_key LIKE 'enf:%' AND status = 'PENDING'")
                .query(Long.class).single();
    }
}
