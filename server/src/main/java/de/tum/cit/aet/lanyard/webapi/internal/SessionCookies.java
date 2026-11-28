package de.tum.cit.aet.lanyard.webapi.internal;

import de.tum.cit.aet.lanyard.identity.Authentication;
import jakarta.servlet.http.*;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
class SessionCookies {
    private final Clock clock;

    SessionCookies(Clock clock) {
        this.clock = clock;
    }

    static final String ACCESS = "lanyard_at";
    static final String REFRESH = "lanyard_rt";
    static final String CSRF = "lanyard_csrf";
    static final String LOGIN = "lanyard_login";
    static final String LINK = "lanyard_gh_link";

    void set(HttpServletResponse response, Authentication.Session session) {
        set(response, ACCESS, session.accessToken(), "/", true, "Strict",
                Duration.between(clock.instant(), session.accessExpiresAt()).plusHours(8));
        set(response, REFRESH, session.refreshToken(), "/api/session", true, "Strict", Duration.ofHours(8));
    }

    void clear(HttpServletResponse response) {
        set(response, ACCESS, "", "/", true, "Strict", Duration.ZERO);
        set(response, REFRESH, "", "/api/session", true, "Strict", Duration.ZERO);
    }

    static void set(HttpServletResponse response, String name, String value, String path, boolean httpOnly,
                    String sameSite, Duration lifetime) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value).path(path).secure(true)
                .httpOnly(httpOnly).sameSite(sameSite).maxAge(lifetime).build().toString());
    }

    static String read(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        return cookies == null ? null : Arrays.stream(cookies).filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue).findFirst().orElse(null);
    }
}
