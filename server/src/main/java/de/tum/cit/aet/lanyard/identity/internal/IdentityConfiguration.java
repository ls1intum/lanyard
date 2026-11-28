package de.tum.cit.aet.lanyard.identity.internal;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("lanyard.keycloak")
record IdentityConfiguration(URI issuerUri, String clientId, @DefaultValue("lanyard-admin") String adminRole,
                             @DefaultValue Claims claims) {
    IdentityConfiguration {
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalArgumentException("lanyard.keycloak.client-id is required");
        }
    }

    record Claims(@DefaultValue("preferred_username") String tumId, @DefaultValue("name") String name,
                  @DefaultValue("email") String email, @DefaultValue("resource_access") String roles) {}
}
