package de.tum.cit.aet.lanyard.identity;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/** TUM sign-in through Keycloak, the session cookies, and the link of a user to their GitHub account. */
public interface Authentication {

    Redirect startSignIn(String returnTo);

    SignIn finishSignIn(String cookie, String code, String state);

    Session refresh(String refreshToken);

    Caller authenticate(String accessToken);

    URI endSession(String refreshToken);

    Redirect startGitHubLink(Caller caller);

    String finishGitHubLink(Caller caller, String cookie, String code, String state, String error);

    record Caller(UUID userId, boolean platformAdmin) {
    }

    record Redirect(URI authorizationUrl, String stateCookie) {
    }

    record Session(String accessToken, String refreshToken, Instant accessExpiresAt) {
    }

    record SignIn(Session session, String returnTo) {
    }
}
