package de.tum.cit.aet.lanyard.identity.internal;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The TUM directory (LDAP) that the TUM ID lookup searches (spec 019), such as {@code ldaps://iauth.tum.de}. Without
 * {@code url}, or with a blank one, the lookup only finds Lanyard's own users. The defaults name the attributes of the
 * TUM identity directory; the bind password is the
 * {@code ldap-password} secret.
 */
@ConfigurationProperties("lanyard.ldap")
record DirectoryConfiguration(String url, String base, String bindDn, @DefaultValue("PT3S") Duration timeout,
        @DefaultValue("10") int limit, @DefaultValue Attributes attributes) {

    DirectoryConfiguration {
        if (url != null && !url.isBlank() && (base == null || base.isBlank())) {
            throw new IllegalArgumentException("lanyard.ldap.base is required with lanyard.ldap.url");
        }
        if (limit < 1 || limit > 50) {
            throw new IllegalArgumentException("lanyard.ldap.limit must be between 1 and 50");
        }
    }

    boolean configured() {
        return url != null && !url.isBlank();
    }

    record Attributes(@DefaultValue("uid") String tumId, @DefaultValue("imVorname") String firstName,
            @DefaultValue("sn") String lastName, @DefaultValue("imHauptEMail") String email) {
    }
}
