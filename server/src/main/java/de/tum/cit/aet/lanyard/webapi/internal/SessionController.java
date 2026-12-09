package de.tum.cit.aet.lanyard.webapi.internal;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.util.HtmlUtils;

import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Controller
@Tag(name = "Session")
class SessionController {

    private static final System.Logger LOG = System.getLogger(SessionController.class.getName());

    private final Authentication identity;

    private final SessionCookies sessions;

    private final Resource webClient;

    SessionController(Authentication identity, SessionCookies sessions, ResourceLoader resources) {
        this.identity = identity;
        this.sessions = sessions;
        this.webClient = resources.getResource("classpath:/static/index.html");
    }

    @GetMapping("/login")
    ResponseEntity<Void> startSignIn(@RequestParam(required = false) String returnTo, HttpServletResponse response) {
        var redirect = identity.startSignIn(returnTo);
        state(response, SessionCookies.LOGIN, redirect.stateCookie(), Duration.ofMinutes(10));
        return redirect(redirect.authorizationUrl());
    }

    @GetMapping("/login/callback")
    ResponseEntity<Void> finishSignIn(@RequestParam(required = false) String code,
            @RequestParam(required = false) String state, HttpServletRequest request, HttpServletResponse response) {
        String cookie = SessionCookies.read(request, SessionCookies.LOGIN);
        state(response, SessionCookies.LOGIN, "", Duration.ZERO);
        try {
            var signIn = identity.finishSignIn(cookie, code, state);
            sessions.set(request, response, signIn.session());
            return redirect(URI.create(signIn.returnTo()));
        }
        catch (DomainProblem error) {
            LOG.log(System.Logger.Level.WARNING, "Sign-in rejected: {0}, remote={1}, route=/login/callback",
                    error.code(), request.getRemoteAddr());
            return redirect(URI.create("/?signin=error&code=" + error.code()));
        }
    }

    @PostMapping("/api/session/refresh")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "refreshSession")
    void refreshSession(HttpServletRequest request, HttpServletResponse response) {
        try {
            sessions.set(request, response, identity.refresh(SessionCookies.read(request, SessionCookies.REFRESH)));
        }
        catch (DomainProblem error) {
            if (error.status() == HttpStatus.UNAUTHORIZED.value()) {
                LOG.log(System.Logger.Level.WARNING, "Session refresh rejected, remote={0}, route=/api/session/refresh",
                        request.getRemoteAddr());
                sessions.clear(response);
            }
            throw error;
        }
    }

    @DeleteMapping("/api/session")
    @ResponseBody
    SignOut signOut(HttpServletRequest request, HttpServletResponse response) {
        try {
            return new SignOut(identity.endSession(SessionCookies.read(request, SessionCookies.REFRESH)));
        }
        finally {
            sessions.clear(response);
        }
    }

    @GetMapping("/github/callback")
    void githubCallback(@RequestParam(required = false) String code, @RequestParam(required = false) String state,
            @RequestParam(required = false) String error, @RequestParam(defaultValue = "false") boolean resume,
            HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        String cookie = SessionCookies.read(request, SessionCookies.LINK);
        String access = SessionCookies.read(request, SessionCookies.ACCESS);
        if (access == null && !resume && cookie != null) {
            // A cross-site OAuth redirect does not carry Strict cookies, and neither does any redirect that follows
            // it. Continue from a same-origin document: the web client's github/callback route shows the loading
            // state and reloads this URL with resume=true, which then carries the cookies.
            response.setContentType("text/html;charset=UTF-8");
            if (webClient.exists()) {
                try (var page = webClient.getInputStream()) {
                    page.transferTo(response.getOutputStream());
                }
                return;
            }
            // Without the web client's build (local development), a plain page continues instead.
            String query = request.getQueryString();
            String next = "/github/callback?" + (query == null ? "" : query + "&") + "resume=true";
            String escaped = HtmlUtils.htmlEscape(next);
            response.getWriter().write("<!doctype html><html lang=\"en\"><title>Continue to Lanyard</title>"
                    + "<meta http-equiv=\"refresh\" content=\"0;url=" + escaped + "\">"
                    + "<main><h1>Continue to Lanyard</h1><a href=\"" + escaped + "\">Continue</a></main></html>");
            return;
        }
        state(response, SessionCookies.LINK, "", Duration.ZERO);
        String result = identity.finishGitHubLink(linkingCaller(access, request, response), cookie, code, state, error);
        response.setStatus(HttpStatus.FOUND.value());
        response.setHeader(HttpHeaders.LOCATION, "/setup?github=" + result);
    }

    /**
     * The access token can expire while the person signs in on GitHub. This top-level navigation does not pass
     * through the web client's refresh logic, so refresh here. Returns {@code null} without a usable session; the
     * link service then rejects the callback.
     */
    private Authentication.Caller linkingCaller(String access, HttpServletRequest request,
            HttpServletResponse response) {
        try {
            return identity.authenticate(access);
        }
        catch (DomainProblem error) {
            if (!"token_expired".equals(error.code())) {
                return null;
            }
        }
        try {
            var session = identity.refresh(SessionCookies.read(request, SessionCookies.REFRESH));
            sessions.set(request, response, session);
            return identity.authenticate(session.accessToken());
        }
        catch (DomainProblem error) {
            return null;
        }
    }

    static void state(HttpServletResponse response, String name, String value, Duration lifetime) {
        SessionCookies.set(response, name, value, true, "Lax", lifetime);
    }

    private static ResponseEntity<Void> redirect(URI target) {
        return ResponseEntity.status(HttpStatus.FOUND).location(target).header("Cache-Control", "no-store").build();
    }

    record SignOut(URI endSessionUrl) {
    }
}
