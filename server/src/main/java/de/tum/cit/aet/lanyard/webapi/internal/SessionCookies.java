package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.Clock;
import java.time.Duration;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.identity.Authentication;

@Component
class SessionCookies {

    private final Clock clock;

    private final CookieCsrfTokenRepository csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse();

    SessionCookies(Clock clock) {
        this.clock = clock;
        // FR-008: Spring Security's cookie CSRF token, readable by the web client and echoed in a header.
        csrfTokens.setCookieName(CSRF);
        csrfTokens.setHeaderName(CSRF_HEADER);
        csrfTokens.setCookiePath("/");
        csrfTokens.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Strict").maxAge(Duration.ofHours(8)));
    }

    static final String ACCESS = "__Host-lanyard_at";

    static final String REFRESH = "__Host-lanyard_rt";

    static final String CSRF = "__Host-lanyard_csrf";

    static final String LOGIN = "__Host-lanyard_login";

    static final String LINK = "__Host-lanyard_gh_link";

    static final String CSRF_HEADER = "X-CSRF-TOKEN";

    void set(HttpServletRequest request, HttpServletResponse response, Authentication.Session session) {
        set(response, ACCESS, session.accessToken(), true, "Strict",
                Duration.between(clock.instant(), session.accessExpiresAt()).plusHours(8));
        set(response, REFRESH, session.refreshToken(), true, "Strict", Duration.ofHours(8));
        // A new or refreshed session gets a new CSRF token, so a token from before sign-in is never reused.
        csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
    }

    CsrfTokenRepository csrfTokens() {
        return csrfTokens;
    }

    void clear(HttpServletResponse response) {
        set(response, ACCESS, "", true, "Strict", Duration.ZERO);
        set(response, REFRESH, "", true, "Strict", Duration.ZERO);
        set(response, CSRF, "", false, "Strict", Duration.ZERO);
    }

    static void set(HttpServletResponse response, String name, String value, boolean httpOnly, String sameSite,
            Duration lifetime) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value).path("/").secure(true)
                .httpOnly(httpOnly).sameSite(sameSite).maxAge(lifetime).build().toString());
    }

    static String read(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        String value = null;
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (name.equals(cookie.getName())) {
                    if (value != null) {
                        return null;
                    }
                    value = cookie.getValue();
                }
            }
        }
        return value;
    }
}
