package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Deleting a project (PRJ-9, DD-35) and removing an org from Lanyard without changing GitHub (spec 017). */
class DeletionIntegrationTest extends PhaseTwoIntegration {

    private void approve(UUID request) throws Exception {
        response(
                signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), maintainer),
                200);
    }

    @Test
    void deletingAProjectEndsItsAccessAndCanDeleteItsTeamsPrj9() throws Exception {
        member(student);
        request(other, project);
        mvc.perform(signed(delete("/api/projects/{id}", project).param("preview", "true"), maintainer))
                .andExpect(status().isForbidden());
        mvc.perform(signed(delete("/api/projects/{id}", project).param("preview", "true"), owner))
                .andExpect(status().isForbidden());
        mvc.perform(signed(delete("/api/projects/{id}", project).param("preview", "true").param("deleteTeams", "true"),
                admin)).andExpect(status().isOk()).andExpect(jsonPath("$.applied").value(false))
                .andExpect(jsonPath("$.peopleLosingAccess").value(2)).andExpect(jsonPath("$.openRequests").value(1))
                .andExpect(jsonPath("$.teamsToDelete.length()").value(2));
        assertThat(count("SELECT count(*) FROM project WHERE id = ?", project)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type IN ('REMOVE_MEMBER', 'DELETE_TEAM')"))
                .isZero();

        mvc.perform(signed(delete("/api/projects/{id}", project).param("deleteTeams", "true"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.applied").value(true));

        mvc.perform(signed(get("/api/projects/{id}", project), admin)).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM membership WHERE project_id = ?", project)).isZero();
        assertThat(count("SELECT count(*) FROM access_grant WHERE project_id = ?", project)).isZero();
        assertThat(count("SELECT count(*) FROM github_team WHERE project_id = ?", project)).isZero();
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'REMOVE_MEMBER'")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'DELETE_TEAM'")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'PROJECT_DELETED'")).isEqualTo(1);
        // Nobody is told that a deleted project lacks a maintainer.
        assertThat(count("SELECT count(*) FROM mail_outbox WHERE subject LIKE '%no active maintainer%'")).isZero();
        processWork();
        assertThat(UPSTREAM.teams).doesNotContainKeys("alpha-developers", "alpha-maintainers");
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-7", "github-8");
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE status <> 'DONE'")).isZero();
        assertThat(tasks.unappliedOutcomes(500)).isEmpty();
    }

    @Test
    void deletingAProjectKeepsItsTeamsUnlessAskedPrj9() throws Exception {
        member(student);
        mvc.perform(signed(delete("/api/projects/{id}", project), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.teamsToDelete.length()").value(0));
        processWork();
        assertThat(UPSTREAM.teams).containsKeys("alpha-developers", "alpha-maintainers");
        assertThat(UPSTREAM.activeUsers).doesNotContain("github-8");
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'DELETE_TEAM'")).isZero();
    }

    @Test
    void deletingAProjectBeingSetUpCancelsItsTeamSetupPrj9() throws Exception {
        UUID beta = project(org, "Beta", admin);
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'CREATE_TEAM' AND status = 'PENDING'"))
                .isEqualTo(2);
        mvc.perform(signed(delete("/api/projects/{id}", beta).param("deleteTeams", "true"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.teamsToDelete.length()").value(0));
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE status = 'PENDING'")).isZero();
        processWork();
        assertThat(UPSTREAM.teams).doesNotContainKeys("beta-developers", "beta-maintainers");
    }

    @Test
    void deletingAnOrgRemovesItFromLanyardButChangesNothingOnGitHubSpec017() throws Exception {
        member(student);
        approve(request(other, project));
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type = 'ADD_MEMBER' AND status = 'PENDING'"))
                .isEqualTo(1);
        mvc.perform(signed(body(post("/api/organizations/{id}/legacy-exemptions", org), Map.of("subjectType", "USER",
                "githubId", 35, "name", "github-35", "endsOn", "2027-03-31", "reason", "Thesis")), owner))
                .andExpect(status().isCreated());
        mvc.perform(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", true)), owner))
                .andExpect(status().isAccepted());
        var teamsBefore = Map.copyOf(UPSTREAM.teams);

        mvc.perform(signed(delete("/api/organizations/{id}", org).param("preview", "true"), owner))
                .andExpect(status().isForbidden());
        mvc.perform(signed(delete("/api/organizations/{id}", org).param("preview", "true"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.applied").value(false))
                .andExpect(jsonPath("$.projects").value(1)).andExpect(jsonPath("$.peopleWithAccess").value(3));
        assertThat(count("SELECT count(*) FROM github_org WHERE id = ?", org)).isEqualTo(1);

        mvc.perform(signed(delete("/api/organizations/{id}", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.applied").value(true)).andExpect(jsonPath("$.cancelledTasks").value(1));

        mvc.perform(signed(get("/api/organizations/{id}", org), admin)).andExpect(status().isNotFound());
        mvc.perform(signed(get("/api/projects/{id}", project), admin)).andExpect(status().isNotFound());
        for (String table : new String[] { "project", "github_team", "membership", "access_grant", "legacy_exemption",
                "reconciliation_run", "github_org_owner" }) {
            assertThat(count("SELECT count(*) FROM " + table)).as(table).isZero();
        }
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE status <> 'DONE'")).isZero();
        assertThat(count("SELECT count(*) FROM provisioning_task WHERE type IN ('REMOVE_MEMBER', 'REMOVE_FROM_ORG')"))
                .isZero();
        assertThat(count("SELECT count(*) FROM audit_event WHERE action = 'ORG_DELETED'")).isEqualTo(1);
        processWork();
        // Access on GitHub stays: people, teams and repository roles are untouched.
        assertThat(UPSTREAM.activeUsers).contains("github-7", "github-8");
        assertThat(UPSTREAM.teams).isEqualTo(teamsBefore);
        assertThat(tasks.unappliedOutcomes(500)).isEmpty();
        // The org can be linked again later.
        assertThat(linkAndVerify(admin)).isNotEqualTo(org);
    }
}
