package de.tum.cit.aet.lanyard.provisioning.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@RestController
class GitHubWebhook {

    private static final System.Logger LOG = System.getLogger(GitHubWebhook.class.getName());

    private static final int MAXIMUM_BYTES = 1_048_576;

    private final WebhookInbox inbox;

    private final JsonMapper json;

    private final SecretKeySpec signingKey;

    GitHubWebhook(WebhookInbox inbox, JsonMapper json, @Value("${github-webhook-secret:}") String secret) {
        if (secret.isBlank()) {
            throw new IllegalArgumentException("github-webhook-secret is required");
        }
        this.inbox = inbox;
        this.json = json;
        signingKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @PostMapping("/webhooks/github")
    ResponseEntity<Void> receive(HttpServletRequest request,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestHeader(value = "X-GitHub-Delivery", required = false) String delivery,
            @RequestHeader(value = "X-GitHub-Event", required = false) String event) throws IOException {
        byte[] bytes = request.getInputStream().readNBytes(MAXIMUM_BYTES + 1);
        if (bytes.length > MAXIMUM_BYTES) {
            return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).build();
        }
        if (!matches(bytes, signature)) {
            LOG.log(System.Logger.Level.WARNING, "Webhook signature rejected, remote={0}, route=/webhooks/github",
                    request.getRemoteAddr());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (delivery == null || !delivery.matches("[0-9a-zA-Z-]{1,100}") || event == null
                || !event.matches("[a-z_]{1,60}")) {
            return ResponseEntity.badRequest().build();
        }
        try {
            var body = json.readTree(bytes);
            if (body == null || !body.isObject()) {
                return ResponseEntity.badRequest().build();
            }
            // The verified MAC covers the original bytes. The delivery and event headers are outside the MAC.
            inbox.receive(delivery, event, body, HexFormat.of().parseHex(signature.substring(7)));
            return ResponseEntity.accepted().build();
        }
        catch (JacksonException error) {
            return ResponseEntity.badRequest().build();
        }
    }

    private boolean matches(byte[] body, String signature) {
        if (signature == null || !signature.startsWith("sha256=") || signature.length() != 71) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(signingKey);
            return MessageDigest.isEqual(mac.doFinal(body), HexFormat.of().parseHex(signature.substring(7)));
        }
        catch (IllegalArgumentException error) {
            return false;
        }
        catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }
}
