package de.tum.cit.aet.lanyard.webapi.internal;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Configuration
class ApiSecurity {

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable()).requestCache(cache -> cache.disable())
                .headers(head -> head
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; script-src 'self'; "
                                + "style-src 'self'; img-src 'self' https://avatars.githubusercontent.com; "
                                + "object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"))
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }

    @Bean
    @Order(0)
    OncePerRequestFilter sessionFilter(Authentication authentication, SessionCookies sessions, JsonMapper json,
            Environment environment) {
        return new ApiSessionFilter(authentication, sessions, json, environment.acceptsProfiles(Profiles.of("e2e")));
    }

    private static class ApiSessionFilter extends OncePerRequestFilter {

        private static final System.Logger LOG = System.getLogger(ApiSessionFilter.class.getName());

        private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

        /** Everything else is the web client's static build, which needs neither a session nor CSRF checks. */
        private static final RequestMatcher SERVER_ROUTES = paths(
                WebClientResources.SERVER_ROUTES.stream().map(route -> "/" + route + "/**").toArray(String[]::new));

        private static final RequestMatcher PUBLIC_GET = paths("/login", "/login/callback", "/github/callback",
                "/github/installed", "/actuator/health/**", "/v3/api-docs");

        private static final RequestMatcher PUBLIC_READS = paths("/api/organizations",
                "/api/organizations/{id:[0-9a-fA-F-]+}", "/api/organizations/{id:[0-9a-fA-F-]+}/projects",
                "/api/projects", "/api/projects/{id:[0-9a-fA-F-]+}");

        private static final PathPatternRequestMatcher.Builder MATCHER = PathPatternRequestMatcher.withDefaults();

        private static final RequestMatcher WEBHOOK = MATCHER.matcher(HttpMethod.POST, "/webhooks/github");

        private static final RequestMatcher TEST_CLOCK = MATCHER.matcher(HttpMethod.POST, "/test/clock");

        private static final RequestMatcher REFRESH = MATCHER.matcher(HttpMethod.POST, "/api/session/refresh");

        private static final RequestMatcher LOGOUT = MATCHER.matcher(HttpMethod.DELETE, "/api/session");

        private final Authentication authentication;

        private final SessionCookies sessions;

        private final JsonMapper json;

        private final boolean endToEnd;

        ApiSessionFilter(Authentication authentication, SessionCookies sessions, JsonMapper json, boolean endToEnd) {
            this.authentication = authentication;
            this.sessions = sessions;
            this.json = json;
            this.endToEnd = endToEnd;
        }

        private static RequestMatcher paths(String... patterns) {
            var matcher = PathPatternRequestMatcher.withDefaults();
            var paths = Arrays.stream(patterns).map(matcher::matcher).toList();
            return request -> paths.stream().anyMatch(path -> path.matches(request));
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            String method = request.getMethod();
            return !SERVER_ROUTES.matches(request)
                    || ("GET".equals(method) || "HEAD".equals(method)) && PUBLIC_GET.matches(request)
                    || WEBHOOK.matches(request) || endToEnd && TEST_CLOCK.matches(request);
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            String access = SessionCookies.read(request, SessionCookies.ACCESS);
            boolean safe = SAFE.contains(request.getMethod());
            String csrf = SessionCookies.read(request, SessionCookies.CSRF);
            response.setHeader("Cache-Control", "no-store");
            if (!safe && (!sessions.validCsrf(access, csrf)
                    || !SessionCookies.sameToken(csrf, request.getHeader("X-CSRF-TOKEN")))) {
                warn(request, "csrf");
                ApiErrors.write(response, json, 403, "csrf");
                return;
            }
            if (!REFRESH.matches(request) && !LOGOUT.matches(request)) {
                try {
                    request.setAttribute("caller", authentication.authenticate(access));
                    if (safe && !sessions.validCsrf(access, csrf)) {
                        sessions.setCsrf(response, access);
                    }
                }
                catch (DomainProblem error) {
                    boolean expired = "token_expired".equals(error.code());
                    if (access != null && !expired) {
                        warn(request, "invalid_session");
                    }
                    if (!safe || !PUBLIC_READS.matches(request) || expired) {
                        ApiErrors.write(response, json, 401, error.code());
                        return;
                    }
                }
            }
            chain.doFilter(request, response);
            if (response.getStatus() == 403) {
                warn(request, "forbidden");
            }
        }

        private static void warn(HttpServletRequest request, String reason) {
            // Log only the route pattern. Paths and query strings may contain personal data or OAuth codes.
            Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            LOG.log(System.Logger.Level.WARNING, "Request rejected: {0}, remote={1}, route={2}", reason,
                    request.getRemoteAddr(), route == null ? "protected endpoint" : route);
        }
    }
}
