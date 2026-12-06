package de.tum.cit.aet.lanyard.identity.internal;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;

import tools.jackson.databind.JsonNode;

import de.tum.cit.aet.lanyard.identity.Authentication.Session;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.PublicAddress;

@Component
class Keycloak {

    private static final String OIDC = "/protocol/openid-connect";

    private final IdentityConfiguration config;

    private final PublicAddress address;

    private final Clock clock;

    private final URI internalIssuer;

    private final String secret;

    private final RestClient http;

    private final JwtDecoder decoder;

    Keycloak(IdentityConfiguration config, PublicAddress address, Clock clock,
            @Value("${keycloak-client-secret:}") String secret,
            @Value("${lanyard.keycloak.internal-uri:}") String internalIssuer) {
        if (secret.isBlank()) {
            throw new IllegalArgumentException("keycloak-client-secret is required");
        }
        this.config = config;
        this.address = address;
        this.clock = clock;
        this.secret = secret;
        var issuer = address.require("lanyard.keycloak.issuer-uri", config.issuerUri());
        this.internalIssuer = internalIssuer.isBlank() ? issuer
                : address.require("lanyard.keycloak.internal-uri", URI.create(internalIssuer));
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        http = RestClient.builder().baseUrl(config.issuerUri().toString()).requestFactory(factory).build();
        NimbusJwtDecoder signer = NimbusJwtDecoder.withJwkSource(keys(this.internalIssuer)).build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        signer.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps,
                new JwtIssuerValidator(config.issuerUri().toString()), jwt -> {
                    if (jwt.getExpiresAt() != null && jwt.getAudience() != null
                            && jwt.getAudience().contains(config.clientId())) {
                        return OAuth2TokenValidatorResult.success();
                    }
                    return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
                }));
        decoder = signer;
    }

    private static JWKSource<SecurityContext> keys(URI issuer) {
        var retriever = new DefaultResourceRetriever((int) Duration.ofSeconds(5).toMillis(),
                (int) Duration.ofSeconds(10).toMillis(), JWKSourceBuilder.DEFAULT_HTTP_SIZE_LIMIT);
        try {
            return JWKSourceBuilder.create(URI.create(issuer + OIDC + "/certs").toURL(), retriever).build();
        }
        catch (MalformedURLException error) {
            throw new IllegalArgumentException("Invalid Keycloak issuer URI: " + issuer, error);
        }
    }

    String randomNonce() {
        return FlowCookie.random();
    }

    URI authorize(FlowCookie.Flow flow) {
        return UriComponentsBuilder.fromUri(config.issuerUri()).path(OIDC + "/auth")
                .queryParam("client_id", config.clientId()).queryParam("response_type", "code")
                .queryParam("redirect_uri", address.path("/login/callback")).queryParam("scope", "openid profile email")
                .queryParam("state", flow.state()).queryParam("nonce", flow.binding())
                .queryParam("code_challenge", FlowCookie.challenge(flow.verifier()))
                .queryParam("code_challenge_method", "S256").build().encode().toUri();
    }

    URI logout() {
        return UriComponentsBuilder.fromUri(config.issuerUri()).path(OIDC + "/logout")
                .queryParam("client_id", config.clientId()).queryParam("post_logout_redirect_uri", address.path("/"))
                .build().encode().toUri();
    }

    void logout(String refreshToken) {
        var form = new LinkedMultiValueMap<String, String>();
        form.set("refresh_token", refreshToken);
        http.post().uri(internalIssuer + OIDC + "/logout")
                .headers(headers -> headers.setBasicAuth(config.clientId(), secret))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().toBodilessEntity();
    }

    record Tokens(Session session, Jwt access, Jwt identity) {
    }

    Tokens exchange(String code, FlowCookie.Flow flow) {
        return tokens(Map.of("grant_type", "authorization_code", "code", code, "code_verifier", flow.verifier(),
                "redirect_uri", address.path("/login/callback").toString()), flow.binding());
    }

    Tokens refresh(String refreshToken) {
        return tokens(Map.of("grant_type", "refresh_token", "refresh_token", refreshToken), null);
    }

    private Tokens tokens(Map<String, String> fields, String nonce) {
        var form = new LinkedMultiValueMap<String, String>();
        fields.forEach(form::set);
        var response = http.post().uri(internalIssuer + OIDC + "/token")
                .headers(headers -> headers.setBasicAuth(config.clientId(), secret))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(JsonNode.class);
        if (response == null) {
            throw new JwtException("Missing token response");
        }
        Jwt access = accessToken(response.path("access_token").asString(""));
        Jwt identity = nonce == null ? null : decoder.decode(response.path("id_token").asString(""));
        if (identity != null && (!nonce.equals(identity.getClaimAsString("nonce")) || identity.getSubject() == null
                || !identity.getSubject().equals(access.getSubject()))) {
            throw new JwtException("Invalid identity token");
        }
        String refresh = response.path("refresh_token").asString("");
        if (refresh.isBlank()) {
            throw new JwtException("Missing refresh token");
        }
        return new Tokens(new Session(access.getTokenValue(), refresh, access.getExpiresAt()), access, identity);
    }

    Jwt accessToken(String value) {
        if (value == null || value.isBlank()) {
            throw new DomainProblem(401, "not_signed_in");
        }
        try {
            Jwt jwt = decoder.decode(value);
            if (!clock.instant().isBefore(jwt.getExpiresAt())) {
                throw new DomainProblem(401, "token_expired");
            }
            if (!"Bearer".equals(jwt.getClaimAsString("typ")) || jwt.getSubject() == null
                    || jwt.getSubject().isBlank()) {
                throw new DomainProblem(401, "not_signed_in");
            }
            return jwt;
        }
        catch (JwtValidationException error) {
            boolean expired = error.getErrors().stream().anyMatch(
                    item -> item.getDescription() != null && item.getDescription().startsWith("Jwt expired at "));
            throw new DomainProblem(401, expired ? "token_expired" : "not_signed_in");
        }
        catch (JwtException | IllegalArgumentException error) {
            throw new DomainProblem(401, "not_signed_in");
        }
    }

    String tumId(Jwt jwt) {
        return Accounts.normalize(jwt.getClaimAsString(config.claims().tumId()));
    }

    String name(Jwt jwt) {
        return jwt.getClaimAsString(config.claims().name());
    }

    String email(Jwt jwt) {
        return jwt.getClaimAsString(config.claims().email());
    }

    boolean admin(Jwt jwt) {
        Object value = jwt.getClaims().get(config.claims().roles());
        if (value instanceof Map<?, ?> groups) {
            Object client = groups.get(config.clientId());
            value = client instanceof Map<?, ?> claims ? claims.get("roles") : groups.get("roles");
        }
        return value instanceof Collection<?> roles && roles.contains(config.adminRole());
    }
}
