package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.handler;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.Cookie;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.UriComponentsBuilder;

import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;

class IdentityIntegrationTest extends ServerIntegration {

    @Test
    void protectedApiHandlersRequireACaller() {
        var routes = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        var publicReads = Set.of("/api/organizations", "/api/organizations/{id}", "/api/organizations/{id}/projects",
                "/api/projects", "/api/projects/{id}");
        routes.getHandlerMethods().forEach((route, handler) -> {
            for (String path : route.getPatternValues()) {
                Set<RequestMethod> methods = route.getMethodsCondition().getMethods();
                boolean publicRead = methods.equals(Set.of(RequestMethod.GET)) && publicReads.contains(path);
                boolean session = path.equals("/api/session/refresh") && methods.equals(Set.of(RequestMethod.POST))
                        || path.equals("/api/session") && methods.equals(Set.of(RequestMethod.DELETE));
                if (path.startsWith("/api/") && !publicRead && !session) {
                    assertThat(handler.getMethodParameters()).as("Caller required for %s", route)
                            .anyMatch(parameter -> {
                                var attribute = parameter.getParameterAnnotation(RequestAttribute.class);
                                return parameter.getParameterType() == Caller.class && attribute != null
                                        && attribute.required();
                            });
                }
            }
        });
    }

    @Test
    void requiresTheCurrentSessionForCsrfAndTheRegisteredIdentityForAuthentication() throws Exception {
        var first = person("first", 0, false, false);
        var second = person("second", 0, false, false);
        mvc.perform(get("/api/access-periods")).andExpect(status().isUnauthorized());
        mvc.perform(signed(put("/api/me/picture-confirmation"), first.cookie(), csrfCookie(second.cookie())))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf"));
        UPSTREAM.subjectOverride = GitHubAndKeycloakStub.subject(second.tumId());
        mvc.perform(
                get("/api/me").cookie(token(first.tumId(), false, NOW.plusSeconds(100), "lanyard", UPSTREAM.issuer())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiresAdminMailEligibility() throws Exception {
        var admin = person("admin", 0, true, false);
        assertThat(users.platformAdminContacts()).extracting(UserDirectory.Contact::id).containsExactly(admin.id());
        time(NOW.plusSeconds(24 * 60 * 60));
        assertThat(users.platformAdminContacts()).isEmpty();
    }

    @Test
    void requiresAVerifiedBindingForPreviouslySignedInAccounts() throws Exception {
        var account = person("tum-student", 0, false, false);
        sql.sql("UPDATE user_account SET oidc_issuer = NULL, oidc_subject = NULL WHERE id = ?").param(account.id())
                .update();
        var start = mvc.perform(get("/login")).andExpect(status().isFound()).andReturn().getResponse();
        var params = UriComponentsBuilder.fromUriString(start.getRedirectedUrl()).build().getQueryParams();
        UPSTREAM.nonce = params.getFirst("nonce");
        mvc.perform(get("/login/callback").cookie(start.getCookie("__Host-lanyard_login"))
                .param("state", params.getFirst("state")).param("code", "accepted"))
                .andExpect(redirectedUrl("/?signin=error&code=identity_mismatch"))
                .andExpect(cookie().doesNotExist(ACCESS_COOKIE));
        assertThat(users.get(account.id()).lastSignInAt()).isEqualTo(NOW);
        assertThat(sql.sql("SELECT oidc_subject IS NULL FROM user_account WHERE id = ?").param(account.id())
                .query(Boolean.class).single()).isTrue();
    }

    @Test
    void authenticatesOnlyValidTokensAndProtectsWritesWithCsrf() throws Exception {
        var person = person("student", 0, true, false);
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("not_signed_in")).andExpect(cookie().doesNotExist(CSRF_COOKIE));
        mvc.perform(
                get("/api/me").cookie(token(person.tumId(), true, NOW.minusSeconds(1), "lanyard", UPSTREAM.issuer())))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("token_expired"));
        mvc.perform(get("/api/me").cookie(token(person.tumId(), true, NOW.plusSeconds(50), "wrong", UPSTREAM.issuer())))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me")
                .cookie(token(person.tumId(), true, NOW.plusSeconds(50), "lanyard", "https://wrong.test")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(new Cookie(ACCESS_COOKIE, person.cookie().getValue() + "invalid")))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                get("/api/me").cookie(token(person.tumId(), false, NOW.plusSeconds(50), "lanyard", UPSTREAM.issuer())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles.platformAdmin").value(false));
        mvc.perform(put("/api/me/picture-confirmation").cookie(person.cookie())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf"));
        mvc.perform(signed(put("/api/me/picture-confirmation"), person)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("github_not_linked"));
    }

    @Test
    void claimsPlaceholderThroughCodeFlowAndRotatesCookies() throws Exception {
        var placeholder = users.findOrCreatePlaceholder("tum-student");
        var start = mvc.perform(get("/login").param("returnTo", "https://elsewhere.test")).andExpect(status().isFound())
                .andReturn().getResponse();
        var query = UriComponentsBuilder.fromUriString(start.getRedirectedUrl()).build().getQueryParams();
        assertThat(query.getFirst("code_challenge_method")).isEqualTo("S256");
        UPSTREAM.nonce = query.getFirst("nonce");
        var loginCookie = start.getCookie("__Host-lanyard_login");
        assertThat(loginCookie).isNotNull();
        mvc.perform(get("/login/callback").cookie(loginCookie).param("state", "wrong").param("code", "accepted"))
                .andExpect(redirectedUrl("/?signin=error&code=state_mismatch"));
        assertThat(users.get(placeholder.id()).lastSignInAt()).isNull();
        var session = mvc
                .perform(get("/login/callback").cookie(loginCookie).param("state", query.getFirst("state"))
                        .param("code", "accepted"))
                .andExpect(redirectedUrl("/")).andExpect(cookie().httpOnly(ACCESS_COOKIE, true))
                .andExpect(cookie().secure(ACCESS_COOKIE, true)).andExpect(cookie().path(REFRESH_COOKIE, "/"))
                .andExpect(cookie().httpOnly(CSRF_COOKIE, false)).andReturn().getResponse();
        assertThat(users.get(placeholder.id()).lastSignInAt()).isEqualTo(NOW);
        assertThat(users.platformAdminContacts()).extracting(UserDirectory.Contact::id)
                .containsExactly(placeholder.id());
        assertThat(sql.sql("SELECT action FROM audit_event").query(String.class).list())
                .containsExactly("PLACEHOLDER_CLAIMED", "SIGNED_IN");
        var access = session.getCookie(ACCESS_COOKIE);
        var csrf = session.getCookie(CSRF_COOKIE);
        var refreshed = mvc
                .perform(signed(post("/api/session/refresh"), access, csrf).cookie(session.getCookie(REFRESH_COOKIE)))
                .andExpect(status().isNoContent()).andExpect(cookie().value(REFRESH_COOKIE, "rotated-refresh"))
                .andReturn().getResponse();
        assertThat(refreshed.getCookie(CSRF_COOKIE).getValue()).isNotEqualTo(csrf.getValue());
        assertThat(users.platformAdminContacts()).isEmpty();
        mvc.perform(signed(post("/api/session/refresh"), access, csrf).cookie(new Cookie(REFRESH_COOKIE, "dead")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("session_expired"));
        mvc.perform(signed(delete("/api/session"), refreshed.getCookie(ACCESS_COOKIE), refreshed.getCookie(CSRF_COOKIE))
                .cookie(refreshed.getCookie(REFRESH_COOKIE))).andExpect(status().isOk())
                .andExpect(cookie().maxAge(ACCESS_COOKIE, 0)).andExpect(cookie().maxAge(REFRESH_COOKIE, 0))
                .andExpect(cookie().maxAge(CSRF_COOKIE, 0)).andExpect(jsonPath("$.endSessionUrl").value("/"));
        assertThat(UPSTREAM.signedOut).isTrue();
    }

    @Test
    void linksVerifiedGithubIdentityOnceAndRequiresMatchingSignedInUser() throws Exception {
        var first = person("first", 0, false, false);
        var second = person("second", 0, false, false);
        var start = mvc.perform(signed(post("/api/me/github/link"), first)).andExpect(status().isOk()).andReturn()
                .getResponse();
        String authorization = json.readTree(start.getContentAsString()).required("authorizationUrl").asString();
        var params = UriComponentsBuilder.fromUriString(authorization).build().getQueryParams();
        assertThat(params.getFirst("prompt")).isEqualTo("select_account");
        assertThat(params.getFirst("allow_signup")).isEqualTo("false");
        Cookie state = start.getCookie("__Host-lanyard_gh_link");
        assertThat(state).isNotNull();
        String stateValue = params.getFirst("state");
        mvc.perform(
                get("/github/callback").cookie(state, second.cookie()).param("state", stateValue).param("code", "good"))
                .andExpect(redirectedUrl("/setup?github=state_mismatch"));
        mvc.perform(get("/github/callback?state={state}&code=good", stateValue).cookie(state))
                .andExpect(status().isOk()).andExpect(content().string(Matchers.containsString("resume=true")));
        mvc.perform(get("/github/callback").cookie(state, first.cookie()).param("state", stateValue).param("error",
                "access_denied")).andExpect(redirectedUrl("/setup?github=cancelled"));
        mvc.perform(
                get("/github/callback").cookie(state, first.cookie()).param("state", stateValue).param("code", "good"))
                .andExpect(redirectedUrl("/setup?github=linked"));
        assertThat(UPSTREAM.revoked).isTrue();
        assertThat(users.get(first.id()).github().login()).isEqualTo("github-8");
        assertThat(users.get(second.id()).github()).isNull();
        mvc.perform(signed(put("/api/me/picture-confirmation"), first)).andExpect(status().isOk())
                .andExpect(jsonPath("$.openSteps").isEmpty())
                .andExpect(jsonPath("$.github.avatarUrl").value("https://avatars.githubusercontent.com/u/8"));
        mvc.perform(signed(post("/api/me/github/link"), first)).andExpect(status().isConflict());
        var other = mvc.perform(signed(post("/api/me/github/link"), second)).andReturn().getResponse();
        var otherParams = UriComponentsBuilder
                .fromUriString(json.readTree(other.getContentAsString()).required("authorizationUrl").asString())
                .build().getQueryParams();
        mvc.perform(get("/github/callback").cookie(other.getCookie("__Host-lanyard_gh_link"), second.cookie())
                .param("state", otherParams.getFirst("state")).param("code", "good"))
                .andExpect(redirectedUrl("/setup?github=account_taken"));
        assertThat(sql.sql("SELECT action FROM audit_event").query(String.class).list())
                .containsExactly("GITHUB_LINKED");
        mvc.perform(signed(body(put("/api/me/picture-confirmation"), Map.of("githubId", 21)), first))
                .andExpect(status().isOk());
        assertThat(users.get(first.id()).github().id()).isEqualTo("8");
    }
}
