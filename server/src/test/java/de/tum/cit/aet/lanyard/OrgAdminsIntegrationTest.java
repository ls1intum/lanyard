package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.organization.internal.CatalogTestDriver;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

/** Spec 007: GitHub owners become org admins and act as maintainers in every project of their org. */
class OrgAdminsIntegrationTest extends ServerIntegration {

    private Person admin;

    private Person owner;

    private Person student;

    private UUID org;

    private UUID project;

    @BeforeEach
    void orgWithOwner() throws Exception {
        admin = person("admin", 0, true, false);
        owner = person("owner", 7, false, true);
        student = person("student", 8, false, true);
        UPSTREAM.owners.add("github-7");
        UPSTREAM.owners.add("github-20");
        org = linkAndVerify(admin);
        project = project(org, "Alpha", admin);
        processWork();
    }

    @Test
    void ownersAreReadAtVerificationAndListedForPlatformAdminsUs1Us4() throws Exception {
        mvc.perform(signed(get("/api/me"), owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.orgAdminOf[0].id").value(org.toString()))
                .andExpect(jsonPath("$.roles.orgAdminOf[0].login").value("sandbox"));
        mvc.perform(signed(get("/api/me"), student)).andExpect(jsonPath("$.roles.orgAdminOf").isEmpty());
        mvc.perform(signed(get("/api/organizations/{id}/admins", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(true)).andExpect(jsonPath("$.readAt").exists())
                .andExpect(jsonPath("$.owners.length()").value(2))
                .andExpect(jsonPath("$.owners[0].login").value("github-20"))
                .andExpect(jsonPath("$.owners[0].userId").doesNotExist())
                .andExpect(jsonPath("$.owners[1].tumId").value("owner"));
        mvc.perform(signed(get("/api/organizations/{id}/admins", org), student)).andExpect(status().isForbidden());
        assertThat(
                sql.sql("SELECT count(*) FROM audit_event WHERE action = 'ORG_ADMIN_ADDED'").query(Long.class).single())
                .isEqualTo(2);
        // An owner without a Lanyard account gains rights as soon as they link the same GitHub account.
        var late = person("late", 20, false, true);
        mvc.perform(signed(get("/api/projects/{id}/requests", project), late)).andExpect(status().isOk());
    }

    @Test
    void orgAdminDecidesRequestsWithoutMaintainerMembershipUs2() throws Exception {
        conduct();
        mvc.perform(signed(get("/api/projects/{id}", project), student))
                .andExpect(jsonPath("$.openForRequests.open").value(true));
        UUID request = uuid(response(signed(
                body(post("/api/projects/{id}/requests", project), Map.of("conductSha256", HASH, "duration", "P4M")),
                student), 201), "id");
        mvc.perform(signed(get("/api/projects/{id}/requests", project), owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(request.toString()));
        mvc.perform(signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), owner))
                .andExpect(status().isOk());
        mvc.perform(signed(body(put("/api/projects/{id}/accepts-requests", project), Map.of("acceptsRequests", false)),
                owner)).andExpect(status().isOk());
        mvc.perform(signed(
                body(post("/api/projects/{id}/requests", project), Map.of("conductSha256", HASH, "duration", "P4M")),
                owner)).andExpect(status().isConflict());
        mvc.perform(signed(body(put("/api/projects/{id}/accepts-requests", project), Map.of("acceptsRequests", true)),
                owner)).andExpect(status().isOk());
        mvc.perform(signed(
                body(post("/api/projects/{id}/requests", project), Map.of("conductSha256", HASH, "duration", "P4M")),
                owner)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("already_has_access"));
        // The public list does not show org admins as maintainers.
        mvc.perform(signed(get("/api/projects/{id}", project), student))
                .andExpect(jsonPath("$.maintainerNames").isEmpty());
    }

    @Test
    void orgAdminAppointsRenewsAndRemovesMaintainersButNotThemselvesUs3() throws Exception {
        var maintainer = person("maintainer", 9, false, true);
        mvc.perform(signed(body(post("/api/projects/{id}/maintainers", project),
                Map.of("tumId", "maintainer", "endsAt", "2027-03-10")), owner)).andExpect(status().isCreated());
        assertThat(sql.sql("SELECT decided_by FROM access_grant WHERE user_id = ?").param(maintainer.id())
                .query(UUID.class).single()).isEqualTo(owner.id());
        mvc.perform(signed(
                body(post("/api/projects/{id}/maintainers", project), Map.of("tumId", "other", "endsAt", "2027-03-10")),
                maintainer)).andExpect(status().isForbidden());
        mvc.perform(signed(
                body(post("/api/projects/{id}/maintainers", project), Map.of("tumId", "other", "endsAt", "2028-03-10")),
                owner)).andExpect(status().isUnprocessableContent());
        mvc.perform(signed(
                body(post("/api/projects/{id}/maintainers", project), Map.of("tumId", "owner", "endsAt", "2027-03-10")),
                owner)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("own_appointment"));
        mvc.perform(signed(body(put("/api/projects/{id}/maintainers/{user}", project, maintainer.id()),
                Map.of("endsAt", "2027-04-10")), owner)).andExpect(status().isOk());
        mvc.perform(signed(get("/api/projects/{id}/maintainers", project), owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.maintainers[0].tumId").value("maintainer"))
                .andExpect(jsonPath("$.orgAdmins[1].tumId").value("owner"));
        mvc.perform(signed(delete("/api/projects/{id}/maintainers/{user}", project, maintainer.id()), owner))
                .andExpect(status().isNoContent());
    }

    @Test
    void formerAndStaleOwnersLoseRightsSc002() throws Exception {
        mvc.perform(signed(get("/api/projects/{id}/requests", project), owner)).andExpect(status().isOk());
        // After 24 hours without a successful read, owner rights are suspended (OD-702).
        time(NOW.plus(Duration.ofHours(25)));
        mvc.perform(signed(get("/api/projects/{id}/requests", project), owner)).andExpect(status().isForbidden());
        mvc.perform(signed(post("/api/organizations/{id}/admins/refresh", org), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(true));
        mvc.perform(signed(get("/api/projects/{id}/requests", project), owner)).andExpect(status().isOk());
        // A webhook leads to a read a few minutes later.
        UPSTREAM.owners.remove("github-7");
        context.publishEvent(new ProvisioningEvents.GitHubChanged(1000, 5000, "organization", "member_removed",
                json.readTree("{}")));
        CatalogTestDriver.readStaleOwners(context);
        mvc.perform(signed(get("/api/projects/{id}/requests", project), owner)).andExpect(status().isOk());
        time(NOW.plus(Duration.ofHours(25)).plus(Duration.ofMinutes(4)));
        CatalogTestDriver.readStaleOwners(context);
        mvc.perform(signed(get("/api/projects/{id}/requests", project), owner)).andExpect(status().isForbidden());
        assertThat(
                sql.sql("SELECT count(*) FROM audit_event WHERE action = 'ORG_ADMIN_REMOVED' AND affected_user_id = ?")
                        .param(owner.id()).query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void orgAdminOfOneOrgHasNoRightsInAnotherSc004() throws Exception {
        sql.sql("INSERT INTO github_org(id, github_id, login, state, installation_id) VALUES (?, 2000, 'other', 'READY', 5000)")
                .param(UUID.randomUUID()).update();
        UUID other = sql.sql("SELECT id FROM github_org WHERE login = 'other'").query(UUID.class).single();
        assertThat(catalog.isOwner(other, 7)).isFalse();
        mvc.perform(signed(get("/api/organizations/{id}/admins", other), owner)).andExpect(status().isForbidden());
    }
}
