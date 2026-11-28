package de.tum.cit.aet.lanyard;

import jakarta.servlet.http.Cookie;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class IdentityIntegrationTest extends ServerIntegration {
    @Test
    void authenticatesOnlyValidTokensAndProtectsWritesWithCsrf() throws Exception {
        var person = person("student", 0, true, false);
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("not_signed_in"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("SameSite=Strict")));
        mvc.perform(get("/api/me").cookie(token(person.tumId(), true, NOW.minusSeconds(1), "lanyard", UPSTREAM.issuer())))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("token_expired"));
        mvc.perform(get("/api/me").cookie(token(person.tumId(), true, NOW.plusSeconds(50), "wrong", UPSTREAM.issuer())))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(token(person.tumId(), true, NOW.plusSeconds(50), "lanyard", "https://wrong.test")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(new Cookie("lanyard_at", person.cookie().getValue() + "invalid")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(token(person.tumId(), false, NOW.plusSeconds(50), "lanyard", UPSTREAM.issuer())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles.platformAdmin").value(false));
        mvc.perform(put("/api/me/picture-confirmation").cookie(person.cookie()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf"));
        mvc.perform(signed(put("/api/me/picture-confirmation"), person))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("github_not_linked"));
    }

    @Test
    void claimsPlaceholderThroughCodeFlowAndRotatesCookies() throws Exception {
        var placeholder = users.findOrCreatePlaceholder("tum-student");
        var start = mvc.perform(get("/login").param("returnTo", "https://elsewhere.test")).andExpect(status().isFound())
                .andReturn().getResponse();
        var query = UriComponentsBuilder.fromUriString(start.getRedirectedUrl()).build().getQueryParams();
        assertThat(query.getFirst("code_challenge_method")).isEqualTo("S256");
        UPSTREAM.nonce = query.getFirst("nonce");
        var loginCookie = start.getCookie("lanyard_login");
        assertThat(loginCookie).isNotNull();
        mvc.perform(get("/login/callback").cookie(loginCookie).param("state", "wrong").param("code", "accepted"))
                .andExpect(redirectedUrl("/?signin=error&code=state_mismatch"));
        assertThat(users.get(placeholder.id()).lastSignInAt()).isNull();
        mvc.perform(get("/login/callback").cookie(loginCookie).param("state", query.getFirst("state")).param("code", "accepted"))
                .andExpect(redirectedUrl("/")).andExpect(cookie().httpOnly("lanyard_at", true))
                .andExpect(cookie().secure("lanyard_at", true)).andExpect(cookie().path("lanyard_rt", "/api/session"));
        assertThat(users.get(placeholder.id()).lastSignInAt()).isEqualTo(NOW);
        assertThat(users.platformAdminContacts()).extracting(UserDirectory.Contact::id).containsExactly(placeholder.id());
        assertThat(sql.sql("SELECT action FROM audit_event").query(String.class).list()).containsExactly("PLACEHOLDER_CLAIMED");
        Cookie csrf = new Cookie("lanyard_csrf", CSRF);
        mvc.perform(post("/api/session/refresh").cookie(csrf, new Cookie("lanyard_rt", "good")).header("X-CSRF-TOKEN", CSRF))
                .andExpect(status().isNoContent()).andExpect(cookie().value("lanyard_rt", "rotated-refresh"));
        mvc.perform(post("/api/session/refresh").cookie(csrf, new Cookie("lanyard_rt", "dead")).header("X-CSRF-TOKEN", CSRF))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("session_expired"));
        var person = new Person(placeholder.id(), "tum-student", false,
                token("tum-student", false, NOW.plusSeconds(100), "lanyard", UPSTREAM.issuer()));
        mvc.perform(signed(delete("/api/session"), person)).andExpect(status().isOk())
                .andExpect(cookie().maxAge("lanyard_at", 0)).andExpect(cookie().maxAge("lanyard_rt", 0))
                .andExpect(jsonPath("$.endSessionUrl").isString());
    }

    @Test
    void linksVerifiedGithubIdentityOnceAndRequiresMatchingSignedInUser() throws Exception {
        var first = person("first", 0, false, false);
        var second = person("second", 0, false, false);
        var start = mvc.perform(signed(post("/api/me/github/link"), first)).andExpect(status().isOk())
                .andReturn().getResponse();
        String authorization = json.readTree(start.getContentAsString()).required("authorizationUrl").asString();
        var params = UriComponentsBuilder.fromUriString(authorization).build().getQueryParams();
        assertThat(params.getFirst("prompt")).isEqualTo("select_account");
        assertThat(params.getFirst("allow_signup")).isEqualTo("false");
        Cookie state = start.getCookie("lanyard_gh_link");
        assertThat(state).isNotNull();
        String stateValue = params.getFirst("state");
        mvc.perform(get("/github/callback").cookie(state, second.cookie()).param("state", stateValue).param("code", "good"))
                .andExpect(redirectedUrl("/setup?github=state_mismatch"));
        mvc.perform(get("/github/callback?state={state}&code=good", stateValue).cookie(state))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("resume=true")));
        mvc.perform(get("/github/callback").cookie(state, first.cookie()).param("state", stateValue).param("error", "access_denied"))
                .andExpect(redirectedUrl("/setup?github=cancelled"));
        mvc.perform(get("/github/callback").cookie(state, first.cookie()).param("state", stateValue).param("code", "good"))
                .andExpect(redirectedUrl("/setup?github=linked"));
        assertThat(UPSTREAM.revoked).isTrue();
        assertThat(users.get(first.id()).github().login()).isEqualTo("github-8");
        assertThat(users.get(second.id()).github()).isNull();
        mvc.perform(signed(put("/api/me/picture-confirmation"), first)).andExpect(status().isOk())
                .andExpect(jsonPath("$.openSteps").isEmpty())
                .andExpect(jsonPath("$.github.avatarUrl").value("https://avatars.githubusercontent.com/u/8"));
        mvc.perform(signed(post("/api/me/github/link"), first)).andExpect(status().isConflict());
        var other = mvc.perform(signed(post("/api/me/github/link"), second)).andReturn().getResponse();
        var otherParams = UriComponentsBuilder.fromUriString(json.readTree(other.getContentAsString()).required("authorizationUrl").asString())
                .build().getQueryParams();
        mvc.perform(get("/github/callback").cookie(other.getCookie("lanyard_gh_link"), second.cookie())
                        .param("state", otherParams.getFirst("state")).param("code", "good"))
                .andExpect(redirectedUrl("/setup?github=account_taken"));
        assertThat(sql.sql("SELECT action FROM audit_event").query(String.class).list()).containsExactly("GITHUB_LINKED");
        mvc.perform(signed(body(put("/api/me/picture-confirmation"), Map.of("githubId", 21)), first)).andExpect(status().isOk());
        assertThat(users.get(first.id()).github().id()).isEqualTo("8");
    }
}
