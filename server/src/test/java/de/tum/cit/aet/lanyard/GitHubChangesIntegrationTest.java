package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;
import de.tum.cit.aet.lanyard.provisioning.TaskRequests;
import de.tum.cit.aet.lanyard.provisioning.internal.ProvisioningTestDriver;

/** Platform admins read the GitHub change log with failed, retrying and queued changes (REQ-6). */
class GitHubChangesIntegrationTest extends ServerIntegration {

    @Test
    void listsFailedAndRetryingChangesWithTheirErrors() throws Exception {
        var admin = person("admin", 0, true, false);
        Org org = catalog.githubOrg(linkAndVerify(admin));
        tasks.queue(TaskRequests.member(Type.ADD_MEMBER, null, UUID.randomUUID(), org,
                new Team(5L, "alpha", "DEVELOPER"), new User(99, "github-99"), null));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        UPSTREAM.outage = true;
        tasks.queue(TaskRequests.removeOrg(null, org, new User(8, "github-8")));
        assertThat(ProvisioningTestDriver.work(context)).isTrue();
        tasks.queue(TaskRequests.removeOrg(null, org, new User(9, "github-9")));

        mvc.perform(signed(get("/api/platform/github-changes"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.failed").value(1)).andExpect(jsonPath("$.retrying").value(1))
                .andExpect(jsonPath("$.maxAttempts").value(7)).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].githubLogin").value("github-8"))
                .andExpect(jsonPath("$.items[0].state").value("RETRYING"))
                .andExpect(jsonPath("$.items[0].attempts").value(1))
                .andExpect(jsonPath("$.items[0].lastError").isNotEmpty())
                .andExpect(jsonPath("$.items[0].nextAttemptAt").isNotEmpty())
                .andExpect(jsonPath("$.items[1].githubLogin").value("github-99"))
                .andExpect(jsonPath("$.items[1].state").value("FAILED"))
                .andExpect(jsonPath("$.items[1].failure").value("USER_GONE"))
                .andExpect(jsonPath("$.items[1].teamSlug").value("alpha"))
                .andExpect(jsonPath("$.items[1].organizationLogin").value("sandbox"))
                .andExpect(jsonPath("$.items[1].finishedAt").isNotEmpty())
                .andExpect(jsonPath("$.items[1].nextAttemptAt").doesNotExist());
        mvc.perform(signed(get("/api/platform/github-changes").param("filter", "QUEUED"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].githubLogin").value("github-9"))
                .andExpect(jsonPath("$.items[0].state").value("QUEUED"));
    }

    @Test
    void onlyPlatformAdminsReadTheLog() throws Exception {
        var student = person("student", 8, false, true);
        mvc.perform(signed(get("/api/platform/github-changes"), student)).andExpect(status().isForbidden());
        var admin = person("admin", 0, true, false);
        mvc.perform(signed(get("/api/platform/github-changes").param("size", "0"), admin))
                .andExpect(status().isUnprocessableContent());
    }
}
