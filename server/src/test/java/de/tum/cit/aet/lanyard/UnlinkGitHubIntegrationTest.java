package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Platform admins unlink a wrongly linked GitHub account once the person has no open access (spec 018, ACC-3). */
class UnlinkGitHubIntegrationTest extends PhaseTwoIntegration {

    @Test
    void unlinksOnlyAfterTheAccessIsClosedSpec018() throws Exception {
        member(student);
        request(other, project);
        mvc.perform(signed(delete("/api/users/{id}/github", student.id()), maintainer))
                .andExpect(status().isForbidden());
        mvc.perform(signed(delete("/api/users/{id}/github", admin.id()), admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("own_unlink"));
        mvc.perform(signed(delete("/api/users/{id}/github", UUID.randomUUID()), admin))
                .andExpect(status().isNotFound());
        // An active membership and a pending request both keep the link.
        mvc.perform(signed(delete("/api/users/{id}/github", student.id()), admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("open_access"));
        mvc.perform(signed(delete("/api/users/{id}/github", other.id()), admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("open_access"));

        mvc.perform(signed(post("/api/users/{id}/offboard", student.id()), admin)).andExpect(status().isOk());
        mvc.perform(signed(delete("/api/users/{id}/github", student.id()), admin)).andExpect(status().isNoContent());

        assertThat(count("SELECT count(*) FROM linked_account WHERE user_id = ?", student.id())).isZero();
        assertThat(count("SELECT count(*) FROM linked_account WHERE github_id = 8")).isZero();
        assertThat(
                count("SELECT count(*) FROM user_account WHERE id = ? AND picture_confirmed_at IS NULL", student.id()))
                .isEqualTo(1);
        assertThat(
                count("SELECT count(*) FROM audit_event WHERE action = 'GITHUB_UNLINKED' AND old_value = '8:github-8'"))
                .isEqualTo(1);
        mvc.perform(signed(delete("/api/users/{id}/github", student.id()), admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_linked"));
        // The person is asked to link GitHub again.
        mvc.perform(signed(get("/api/me"), student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.github").doesNotExist());
    }
}
