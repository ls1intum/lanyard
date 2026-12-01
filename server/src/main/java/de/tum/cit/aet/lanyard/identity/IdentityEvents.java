package de.tum.cit.aet.lanyard.identity;

import java.util.UUID;

/** Events that the identity module publishes for other modules. */
public interface IdentityEvents {

    record GitHubLinked(UUID userId) {
    }
}
