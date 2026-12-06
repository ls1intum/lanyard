package de.tum.cit.aet.lanyard.webapi.internal;

import static org.springframework.security.web.util.matcher.RequestMatchers.allOf;
import static org.springframework.security.web.util.matcher.RequestMatchers.anyOf;
import static org.springframework.security.web.util.matcher.RequestMatchers.not;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Configuration
class ApiSecurity {

    private static final PathPatternRequestMatcher.Builder PATH = PathPatternRequestMatcher.withDefaults();

    private static final System.Logger LOG = System.getLogger(ApiSecurity.class.getName());

    /** Everything else is the web client's static build, which needs neither a session nor CSRF checks. */
    private static final RequestMatcher SERVER_ROUTES = paths(
            WebClientResources.SERVER_ROUTES.stream().map(route -> "/" + route + "/**").toArray(String[]::new));

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private static final RequestMatcher SAFE = request -> SAFE_METHODS.contains(request.getMethod());

    private static final RequestMatcher GET_OR_HEAD = request -> "GET".equals(request.getMethod())
            || "HEAD".equals(request.getMethod());

    private static final RequestMatcher PUBLIC_GET = allOf(GET_OR_HEAD, paths("/login", "/login/callback",
            "/github/callback", "/github/installed", "/actuator/health/**", "/v3/api-docs"));

    private static final RequestMatcher PROJECT_MEMBERS = allOf(GET_OR_HEAD,
            PATH.matcher(MembershipController.PROJECT_MEMBERS_PATH));

    private static final DefaultBearerTokenResolver BEARER_TOKENS = new DefaultBearerTokenResolver();

    private static final RequestMatcher PUBLIC_READS = allOf(SAFE,
            paths("/api/organizations", "/api/organizations/{id:[0-9a-fA-F-]+}",
                    "/api/organizations/{id:[0-9a-fA-F-]+}/projects", "/api/projects",
                    "/api/projects/{id:[0-9a-fA-F-]+}"));

    private static final RequestMatcher WEBHOOK = PATH.matcher(HttpMethod.POST, "/webhooks/github");

    private static final RequestMatcher TEST_CLOCK = PATH.matcher(HttpMethod.POST, "/test/clock");

    private static final RequestMatcher REFRESH_OR_SIGN_OUT = anyOf(
            PATH.matcher(HttpMethod.POST, "/api/session/refresh"), PATH.matcher(HttpMethod.DELETE, "/api/session"));

    @Bean
    SecurityFilterChain security(HttpSecurity http, Authentication authentication, SessionCookies sessions,
            PermissionCheck permissions, JsonMapper json, Environment environment) throws Exception {
        RequestMatcher publicRoutes = anyOf(PUBLIC_GET, WEBHOOK);
        if (environment.acceptsProfiles(Profiles.of("e2e"))) {
            publicRoutes = anyOf(publicRoutes, TEST_CLOCK);
        }
        RequestMatcher publicRequests = anyOf(not(SERVER_ROUTES), publicRoutes);
        RequestMatcher sessionRequests = not(anyOf(publicRequests, PROJECT_MEMBERS));
        var otherDenials = new AccessDeniedHandlerImpl();
        // FR-008: Spring Security checks the cookie token in the header of every state-changing session request.
        // The web client reads the raw token from the cookie, so the request handler does not mask it.
        return http
                .csrf(csrf -> csrf.csrfTokenRepository(sessions.csrfTokens())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // The cookie filter authenticates every request, which Spring's session management would treat
                        // as a new sign-in and delete the token. SessionCookies renews it at sign-in and refresh
                        // instead.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                        .ignoringRequestMatchers(publicRequests, PROJECT_MEMBERS))
                .requestCache(cache -> cache.disable())
                // Sign-out is DELETE /api/session; Spring's default POST /logout would also delete the CSRF cookie.
                .logout(logout -> logout.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(head -> head
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; script-src 'self'; "
                                + "style-src 'self'; img-src 'self' https://avatars.githubusercontent.com; "
                                + "object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"))
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .addFilterBefore(new ApiSessionFilter(authentication, json, sessionRequests),
                        AnonymousAuthenticationFilter.class)
                .exceptionHandling(errors -> errors.accessDeniedHandler((request, response, error) -> {
                    if (error instanceof CsrfException) {
                        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                        warn(request, "csrf");
                        ApiErrors.write(response, json, 403, "csrf");
                    }
                    else {
                        otherDenials.handle(request, response, error);
                    }
                }).authenticationEntryPoint((request, response, error) -> {
                    if (PROJECT_MEMBERS.matches(request)) {
                        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                        ApiErrors.write(response, json, 401, "invalid_project_members_token");
                    }
                    else {
                        ApiErrors.write(response, json, 401, "not_signed_in");
                    }
                }))
                .authorizeHttpRequests(auth -> auth.requestMatchers(PROJECT_MEMBERS)
                        .access((authenticationResult, context) -> new AuthorizationDecision(
                                permissions.canListActiveProjectMembers(projectMembersToken(context.getRequest()))))
                        .requestMatchers(publicRequests, PUBLIC_READS, REFRESH_OR_SIGN_OUT).permitAll().anyRequest()
                        .authenticated())
                .build();
    }

    private static String projectMembersToken(HttpServletRequest request) {
        if (Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION)).size() != 1) {
            return null;
        }
        try {
            return BEARER_TOKENS.resolve(request);
        }
        catch (OAuth2AuthenticationException error) {
            return null;
        }
    }

    private static RequestMatcher paths(String... patterns) {
        return anyOf(Arrays.stream(patterns).map(PATH::matcher).toArray(RequestMatcher[]::new));
    }

    private static void warn(HttpServletRequest request, String reason) {
        // Log only the route pattern. Paths and query strings may contain personal data or OAuth codes.
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        LOG.log(System.Logger.Level.WARNING, "Request rejected: {0}, remote={1}, route={2}", reason,
                request.getRemoteAddr(), route == null ? "protected endpoint" : route);
    }

    private static class ApiSessionFilter extends OncePerRequestFilter {

        private final Authentication authentication;

        private final JsonMapper json;

        private final RequestMatcher sessionRequests;

        ApiSessionFilter(Authentication authentication, JsonMapper json, RequestMatcher sessionRequests) {
            this.authentication = authentication;
            this.json = json;
            this.sessionRequests = sessionRequests;
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return !sessionRequests.matches(request);
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            String access = SessionCookies.read(request, SessionCookies.ACCESS);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            // FR-007 and FR-009: refresh and sign-out can use the refresh cookie after access expires.
            if (!REFRESH_OR_SIGN_OUT.matches(request)) {
                try {
                    var caller = authentication.authenticate(access);
                    var context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(
                            new PreAuthenticatedAuthenticationToken(caller, null, AuthorityUtils.NO_AUTHORITIES));
                    SecurityContextHolder.setContext(context);
                }
                catch (DomainProblem error) {
                    boolean expired = "token_expired".equals(error.code());
                    if (access != null && !expired) {
                        warn(request, "invalid_session");
                    }
                    // Catalog reads also report expiry so the web client can refresh and retry with the caller.
                    if (expired) {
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
    }
}
