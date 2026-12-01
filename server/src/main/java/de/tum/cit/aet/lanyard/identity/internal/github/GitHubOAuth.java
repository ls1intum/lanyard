package de.tum.cit.aet.lanyard.identity.internal.github;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.databind.JsonNode;

import de.tum.cit.aet.lanyard.platform.PublicAddress;

@Component
public class GitHubOAuth {

    private final URI web;

    private final String clientId;

    private final String secret;

    private final PublicAddress address;

    private final RestClient api;

    private final RestClient oauth;

    public GitHubOAuth(@Value("${lanyard.github.web-url:https://github.com}") URI web,
            @Value("${lanyard.github.api-url:https://api.github.com}") URI api,
            @Value("${lanyard.github.client-id}") String clientId, @Value("${github-app-client-secret:}") String secret,
            @Value("${lanyard.github.oauth-url:}") String oauthUrl, PublicAddress address) {
        if (clientId.isBlank() || secret.isBlank()) {
            throw new IllegalArgumentException("lanyard.github.client-id and github-app-client-secret are required");
        }
        this.web = address.require("lanyard.github.web-url", web);
        this.clientId = clientId;
        this.secret = secret;
        this.address = address;
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.api = RestClient.builder().baseUrl(address.require("lanyard.github.api-url", api).toString())
                .requestFactory(factory).defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28").build();
        oauth = RestClient.builder()
                .baseUrl(oauthUrl.isBlank() ? web.toString()
                        : address.require("lanyard.github.oauth-url", URI.create(oauthUrl)).toString())
                .requestFactory(factory).build();
    }

    public record Profile(long id, String login) {
    }

    public URI authorize(String state, String challenge) {
        return UriComponentsBuilder.fromUri(web).path("/login/oauth/authorize").queryParam("client_id", clientId)
                .queryParam("redirect_uri", address.path("/github/callback")).queryParam("state", state)
                .queryParam("code_challenge", challenge).queryParam("code_challenge_method", "S256")
                .queryParam("allow_signup", "false").queryParam("prompt", "select_account").build().encode().toUri();
    }

    public Profile verify(String code, String verifier) {
        var form = new LinkedMultiValueMap<String, String>();
        form.set("client_id", clientId);
        form.set("client_secret", secret);
        form.set("code", code);
        form.set("code_verifier", verifier);
        form.set("redirect_uri", address.path("/github/callback").toString());
        var response = oauth.post().uri("/login/oauth/access_token").accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(JsonNode.class);
        String token = response == null ? "" : response.path("access_token").asString("");
        if (token.isBlank()) {
            throw new IllegalStateException("GitHub returned no user token");
        }
        Profile profile;
        try {
            var user = api.get().uri("/user").headers(headers -> headers.setBearerAuth(token)).retrieve()
                    .body(JsonNode.class);
            if (user == null || user.path("id").asLong() <= 0 || user.path("login").asString("").isBlank()) {
                throw new IllegalStateException("GitHub returned no user identity");
            }
            profile = new Profile(user.path("id").asLong(), user.path("login").asString());
        }
        finally {
            api.method(HttpMethod.DELETE).uri("/applications/{id}/token", clientId)
                    .headers(headers -> headers.setBasicAuth(clientId, secret)).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("access_token", token)).retrieve().toBodilessEntity();
        }
        return profile;
    }
}
