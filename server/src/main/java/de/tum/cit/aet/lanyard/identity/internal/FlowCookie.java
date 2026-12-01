package de.tum.cit.aet.lanyard.identity.internal;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

@Component
class FlowCookie {

    static final Duration LIFE = Duration.ofMinutes(10);

    private static final Base64.Encoder ENCODE = Base64.getUrlEncoder().withoutPadding();

    private static final Base64.Decoder DECODE = Base64.getUrlDecoder();

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JsonMapper json;

    private final Clock clock;

    private final byte[] key;

    FlowCookie(JsonMapper json, Clock clock, @Value("${cookie-signing-key:}") String key) {
        this.json = json;
        this.clock = clock;
        this.key = key.getBytes(StandardCharsets.UTF_8);
        if (this.key.length < 32) {
            throw new IllegalArgumentException("cookie-signing-key must contain at least 32 bytes");
        }
    }

    record Flow(String purpose, String state, String verifier, String binding, String returnTo, Instant expires) {
    }

    Flow create(String purpose, String binding, String returnTo) {
        return new Flow(purpose, random(), random(), binding, safePath(returnTo), clock.instant().plus(LIFE));
    }

    String encode(Flow flow) {
        String payload = ENCODE.encodeToString(json.writeValueAsBytes(flow));
        return payload + "." + ENCODE.encodeToString(mac(payload));
    }

    Flow decode(String cookie, String purpose, String state) {
        if (cookie == null || state == null || cookie.length() > 4096) {
            return null;
        }
        try {
            String[] pieces = cookie.split("\\.", -1);
            if (pieces.length != 2 || !MessageDigest.isEqual(mac(pieces[0]), DECODE.decode(pieces[1]))) {
                return null;
            }
            Flow flow = json.readValue(DECODE.decode(pieces[0]), Flow.class);
            return purpose.equals(flow.purpose()) && state.equals(flow.state())
                    && clock.instant().isBefore(flow.expires()) ? flow : null;
        }
        catch (RuntimeException error) {
            return null;
        }
    }

    private byte[] mac(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(text.getBytes(StandardCharsets.US_ASCII));
        }
        catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }

    static String challenge(String verifier) {
        try {
            return ENCODE.encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        }
        catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }

    static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return ENCODE.encodeToString(bytes);
    }

    static String safePath(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        try {
            var uri = URI.create(path);
            String decoded = uri.getPath();
            if (!path.startsWith("/") || path.startsWith("//") || uri.isAbsolute() || uri.getRawAuthority() != null
                    || decoded == null || decoded.startsWith("//") || decoded.contains("\\")
                    || decoded.chars().anyMatch(Character::isISOControl)) {
                return "/";
            }
            return uri.toASCIIString();
        }
        catch (IllegalArgumentException error) {
            return "/";
        }
    }
}
