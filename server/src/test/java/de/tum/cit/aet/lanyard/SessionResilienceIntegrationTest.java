package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;

/** Sessions survive an expired access token during the GitHub link and short Keycloak outages (spec 002). */
class SessionResilienceIntegrationTest extends ServerIntegration {

    @Test
    void fr007KeepsTheSessionWhenKeycloakIsUnavailable() throws Exception {
        var person = person("tum-student", 0, false, false);
        var access = token(person.tumId(), false, NOW.plusSeconds(5), "lanyard", UPSTREAM.issuer());
        var csrf = csrfCookie(access);
        time(NOW.plusSeconds(6));
        mvc.perform(
                signed(post("/api/session/refresh"), access, csrf).cookie(new Cookie(REFRESH_COOKIE, "unavailable")))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("keycloak_unavailable"))
                .andExpect(cookie().doesNotExist(ACCESS_COOKIE)).andExpect(cookie().doesNotExist(REFRESH_COOKIE));
        mvc.perform(signed(post("/api/session/refresh"), access, csrf).cookie(new Cookie(REFRESH_COOKIE, "dead")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("session_expired"))
                .andExpect(cookie().maxAge(ACCESS_COOKIE, 0));
    }

    @Test
    void linksGitHubWhenTheAccessTokenExpiredDuringTheGitHubSignIn() throws Exception {
        var person = person("tum-student", 0, false, false);
        var link = startLink(person);
        var expired = token(person.tumId(), false, NOW.minusSeconds(1), "lanyard", UPSTREAM.issuer());
        mvc.perform(get("/github/callback").cookie(link.cookie(), expired, new Cookie(REFRESH_COOKIE, "valid"))
                .param("state", link.state()).param("code", "good").param("resume", "true"))
                .andExpect(redirectedUrl("/setup?github=linked"))
                .andExpect(cookie().value(REFRESH_COOKIE, "rotated-refresh"));
        assertThat(users.get(person.id()).github()).isNotNull();
    }

    @Test
    void rejectsTheGitHubLinkWhenTheSessionEnded() throws Exception {
        var person = person("tum-student", 0, false, false);
        var link = startLink(person);
        var expired = token(person.tumId(), false, NOW.minusSeconds(1), "lanyard", UPSTREAM.issuer());
        mvc.perform(get("/github/callback").cookie(link.cookie(), expired, new Cookie(REFRESH_COOKIE, "dead"))
                .param("state", link.state()).param("code", "good").param("resume", "true"))
                .andExpect(redirectedUrl("/setup?github=state_mismatch"));
        assertThat(users.get(person.id()).github()).isNull();
    }

    @Test
    void answersFrameworkErrorsWithAProblemCode() throws Exception {
        var person = person("tum-student", 0, false, false);
        mvc.perform(get("/api/projects/not-a-uuid").cookie(person.cookie())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(
                get("/api/projects/{id}/requests", UUID.randomUUID()).param("status", "NOPE").cookie(person.cookie()))
                .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("invalid_input"));
        mvc.perform(signed(patch("/api/me"), person)).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("method_not_allowed"));
    }

    private record Link(Cookie cookie, String state) {
    }

    private Link startLink(Person person) throws Exception {
        var start = mvc.perform(signed(post("/api/me/github/link"), person)).andExpect(status().isOk()).andReturn()
                .getResponse();
        String authorization = json.readTree(start.getContentAsString()).required("authorizationUrl").asString();
        String state = UriComponentsBuilder.fromUriString(authorization).build().getQueryParams().getFirst("state");
        return new Link(start.getCookie("__Host-lanyard_gh_link"), state);
    }
}
