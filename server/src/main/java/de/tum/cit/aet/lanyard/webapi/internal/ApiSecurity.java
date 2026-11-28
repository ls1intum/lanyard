package de.tum.cit.aet.lanyard.webapi.internal;

import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class ApiSecurity {
    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable()).requestCache(cache -> cache.disable())
                .headers(head -> head
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; object-src 'none'; "
                                + "frame-ancestors 'none'; base-uri 'none'; img-src 'self' https://avatars.githubusercontent.com"))
                        .referrerPolicy(policy -> policy.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }

    @Bean
    @Order(0)
    OncePerRequestFilter sessionFilter(Authentication authentication, JsonMapper json) {
        return new ApiSessionFilter(authentication, json);
    }

    private static class ApiSessionFilter extends OncePerRequestFilter {
        private final Authentication authentication;
        private final JsonMapper json;

        ApiSessionFilter(Authentication authentication, JsonMapper json) {
            this.authentication = authentication;
            this.json = json;
        }

        private static final SecureRandom RANDOM = new SecureRandom();
        private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return !request.getRequestURI().startsWith("/api/");
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            String path = request.getRequestURI();
            String csrf = SessionCookies.read(request, SessionCookies.CSRF);
            response.setHeader("Cache-Control", "no-store");
            if (!SAFE.contains(request.getMethod())) {
                String supplied = request.getHeader("X-CSRF-TOKEN");
                if (csrf == null || csrf.length() != 64 || supplied == null || !MessageDigest.isEqual(
                        csrf.getBytes(StandardCharsets.US_ASCII), supplied.getBytes(StandardCharsets.US_ASCII))) {
                    ApiErrors.write(response, json, 403, "csrf");
                    return;
                }
            } else if (csrf == null) {
                byte[] bytes = new byte[32];
                RANDOM.nextBytes(bytes);
                SessionCookies.set(response, SessionCookies.CSRF, HexFormat.of().formatHex(bytes), "/",
                        false, "Strict", Duration.ofHours(8));
            }
            if (!path.equals("/api/session/refresh")) {
                try {
                    request.setAttribute("caller", authentication.authenticate(SessionCookies.read(request, SessionCookies.ACCESS)));
                } catch (DomainProblem error) {
                    boolean publicRead = SAFE.contains(request.getMethod()) && (path.equals("/api/organizations")
                            || path.matches("/api/organizations/[0-9a-fA-F-]+(/projects)?")
                            || path.equals("/api/projects") || path.matches("/api/projects/[0-9a-fA-F-]+"));
                    if (!publicRead || "token_expired".equals(error.code())) {
                        ApiErrors.write(response, json, 401, error.code());
                        return;
                    }
                }
            }
            chain.doFilter(request, response);
        }
    }
}
