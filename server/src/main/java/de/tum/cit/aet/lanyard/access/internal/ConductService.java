package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ConductHealth;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ConductText;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.Settings;

@Service
class ConductService {

    private final ConductCopyRepository copies;

    private final Settings settings;

    private final ConductFetcher fetcher;

    private final Clock clock;

    ConductService(ConductCopyRepository copies, Settings settings, ConductFetcher fetcher, Clock clock) {
        this.copies = copies;
        this.settings = settings;
        this.fetcher = fetcher;
        this.clock = clock;
    }

    ConductText current() {
        return copies.findById(ConductCopy.SINGLETON).flatMap(ConductCopy::text)
                .orElseThrow(() -> new DomainProblem(503, "conduct_unavailable"));
    }

    ConductHealth health() {
        return copies.findById(ConductCopy.SINGLETON).map(ConductCopy::health)
                .orElseGet(() -> new ConductHealth(settings.access().conductSourceUrl(), null, null, null));
    }

    /** Runs only under the conduct-refresh job lock, so no other refresh writes the row meanwhile. */
    void refresh() {
        var source = settings.access().conductSourceUrl();
        try {
            String html = fetcher.fetch(source);
            var copy = copy(source);
            copy.fetched(html, source.toString(), sha256(html), clock.instant());
            copies.save(copy);
        }
        catch (IOException | IllegalArgumentException error) {
            String reason = error instanceof IOException ? error.getMessage()
                    : "Conduct source returned an invalid redirect";
            var copy = copy(source);
            copy.failed(reason);
            copies.save(copy);
        }
    }

    private ConductCopy copy(URI source) {
        return copies.findById(ConductCopy.SINGLETON)
                .orElseGet(() -> new ConductCopy(source.toString(), clock.instant()));
    }

    static String sha256(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        }
        catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
