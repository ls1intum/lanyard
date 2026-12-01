package de.tum.cit.aet.lanyard.webapi.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.identity.Authentication;

@Component
class SessionCookies {

    private final Clock clock;

    private final SecretKeySpec signingKey;

    SessionCookies(Clock clock, @Value("${cookie-signing-key:}") String secret) {
        this.clock = clock;
        signingKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    static final String ACCESS = "__Host-lanyard_at";

    static final String REFRESH = "__Host-lanyard_rt";

    static final String CSRF = "__Host-lanyard_csrf";

    static final String LOGIN = "__Host-lanyard_login";

    static final String LINK = "__Host-lanyard_gh_link";

    void set(HttpServletResponse response, Authentication.Session session) {
        set(response, ACCESS, session.accessToken(), true, "Strict",
                Duration.between(clock.instant(), session.accessExpiresAt()).plusHours(8));
        set(response, REFRESH, session.refreshToken(), true, "Strict", Duration.ofHours(8));
        setCsrf(response, session.accessToken());
    }

    void clear(HttpServletResponse response) {
        set(response, ACCESS, "", true, "Strict", Duration.ZERO);
        set(response, REFRESH, "", true, "Strict", Duration.ZERO);
        set(response, CSRF, "", false, "Strict", Duration.ZERO);
    }

    void setCsrf(HttpServletResponse response, String access) {
        set(response, CSRF, csrfFor(access), false, "Strict", Duration.ofHours(8));
    }

    boolean validCsrf(String access, String csrf) {
        return access != null && csrf != null && csrf.length() == 64 && sameToken(csrfFor(access), csrf);
    }

    static boolean sameToken(String expected, String supplied) {
        return supplied != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    private String csrfFor(String access) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(signingKey);
            mac.update("lanyard/csrf:".getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(mac.doFinal(access.getBytes(StandardCharsets.UTF_8)));
        }
        catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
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
