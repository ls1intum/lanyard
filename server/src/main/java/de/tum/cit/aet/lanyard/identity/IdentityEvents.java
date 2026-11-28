package de.tum.cit.aet.lanyard.identity;

import java.util.UUID;

public interface IdentityEvents {
    record GitHubLinked(UUID userId) {}
}
