package de.tum.cit.aet.lanyard.platform;

import java.net.URI;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Lanyard's public URL, and the check that configured addresses are HTTPS URLs (loopback HTTP only in test profiles).
 */
@Component
public final class PublicAddress {

    private static final Set<String> LOCAL = Set.of("localhost", "127.0.0.1", "[::1]");

    private final URI url;

    private final boolean development;

    private final boolean endToEnd;

    public PublicAddress(@Value("${lanyard.public-url}") URI url, Environment environment) {
        development = environment.acceptsProfiles(Profiles.of("dev", "e2e", "test"));
        endToEnd = environment.acceptsProfiles(Profiles.of("e2e"));
        this.url = require("lanyard.public-url", url);
        if (endToEnd && !LOCAL.contains(this.url.getHost())) {
            throw new IllegalArgumentException("The e2e profile requires a loopback lanyard.public-url");
        }
    }

    public URI require(String name, URI address) {
        if (address == null || address.getHost() == null || address.getUserInfo() != null || address.getQuery() != null
                || address.getFragment() != null) {
            throw invalid(name);
        }
        String host = address.getHost();
        boolean testAddress = development && LOCAL.contains(host)
                || endToEnd && Set.of("github-stub", "keycloak").contains(host);
        if (!"https".equals(address.getScheme()) && !("http".equals(address.getScheme()) && testAddress)) {
            throw invalid(name);
        }
        return address;
    }

    private static IllegalArgumentException invalid(String name) {
        return new IllegalArgumentException(name + " must be an HTTPS URL");
    }

    public URI path(String path) {
        return url.resolve(path);
    }
}
