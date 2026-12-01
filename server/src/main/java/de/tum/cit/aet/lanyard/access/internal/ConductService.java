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

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.Settings;
import de.tum.cit.aet.lanyard.platform.SqlTime;

@Service
class ConductService {

    private final JdbcClient sql;

    private final Settings settings;

    private final ConductFetcher fetcher;

    private final Clock clock;

    ConductService(JdbcClient sql, Settings settings, ConductFetcher fetcher, Clock clock) {
        this.sql = sql;
        this.settings = settings;
        this.fetcher = fetcher;
        this.clock = clock;
    }

    ConductText current() {
        return sql.sql("SELECT html, source_url, sha256, fetched_at FROM conduct_copy WHERE fetched_at IS NOT NULL")
                .query((row, index) -> new ConductText(row.getString("html"), URI.create(row.getString("source_url")),
                        row.getString("sha256"), SqlTime.instant(row, "fetched_at")))
                .optional().orElseThrow(() -> new DomainProblem(503, "conduct_unavailable"));
    }

    ConductHealth health() {
        return sql.sql("SELECT source_url, fetched_at, last_error, first_attempt_at FROM conduct_copy")
                .query((row, index) -> new ConductHealth(URI.create(row.getString("source_url")),
                        SqlTime.instant(row, "fetched_at"), row.getString("last_error"),
                        SqlTime.instant(row, "first_attempt_at")))
                .optional().orElseGet(() -> new ConductHealth(settings.access().conductSourceUrl(), null, null, null));
    }

    void refresh() {
        var source = settings.access().conductSourceUrl();
        try {
            String html = fetcher.fetch(source);
            sql.sql("""
                    INSERT INTO conduct_copy(html, source_url, sha256, fetched_at, first_attempt_at) VALUES (?,?,?,?,?)
                    ON CONFLICT (singleton) DO UPDATE SET html = excluded.html, source_url = excluded.source_url,
                        sha256 = excluded.sha256, fetched_at = excluded.fetched_at, last_error = NULL
                    """).params(html, source.toString(), sha256(html), SqlTime.utc(clock.instant()),
                    SqlTime.utc(clock.instant())).update();
        }
        catch (IOException | IllegalArgumentException error) {
            String reason = error instanceof IOException ? error.getMessage()
                    : "Conduct source returned an invalid redirect";
            sql.sql("""
                    INSERT INTO conduct_copy(source_url, last_error, first_attempt_at) VALUES (?,?,?)
                    ON CONFLICT (singleton) DO UPDATE SET last_error = excluded.last_error
                    """).params(source.toString(), reason, SqlTime.utc(clock.instant())).update();
        }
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
