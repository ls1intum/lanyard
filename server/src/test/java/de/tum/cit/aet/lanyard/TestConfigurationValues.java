package de.tum.cit.aet.lanyard;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import org.springframework.test.context.DynamicPropertyRegistry;

public final class TestConfigurationValues {

    public static final KeyPair KEY = keyPair();

    public static final String WEBHOOK_SECRET = "local-test-webhook-secret";

    private TestConfigurationValues() {
    }

    public static void properties(DynamicPropertyRegistry values, String upstream) {
        values.add("lanyard.public-url", () -> "http://localhost:3000");
        values.add("lanyard.keycloak.issuer-uri", () -> upstream + "/realms/lanyard");
        values.add("lanyard.keycloak.client-id", () -> "lanyard");
        values.add("lanyard.github.client-id", () -> "test-app");
        values.add("lanyard.github.app-slug", () -> "test-app");
        values.add("lanyard.github.web-url", () -> upstream);
        values.add("lanyard.github.api-url", () -> upstream);
        values.add("lanyard.github.write-pause", () -> "PT0S");
        values.add("lanyard.access.conduct-source-url", () -> "https://conduct.example.test");
        values.add("lanyard.jobs.enabled", () -> "false");
        values.add("lanyard.reconciliation.async", () -> "false");
        values.add("lanyard.mail.from", () -> "lanyard@example.test");
        values.add("lanyard.mail.relay-host", () -> "localhost");
        values.add("github-app-private-key", TestConfigurationValues::privatePem);
        values.add("github-app-client-secret", () -> "test-client-secret");
        values.add("github-webhook-secret", () -> WEBHOOK_SECRET);
        values.add("keycloak-client-secret", () -> "test-oidc-secret");
        values.add("cookie-signing-key", () -> "local-test-cookie-signing-key-32-bytes");
    }

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) KEY.getPublic();
    }

    public static RSAPrivateKey privateKey() {
        return (RSAPrivateKey) KEY.getPrivate();
    }

    private static String privatePem() {
        return "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(KEY.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
    }

    private static KeyPair keyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }
        catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }
}
