package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;
import java.time.Instant;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.SqlTime;

/**
 * Records every start of the application server with the commit it was built from, so operators can tell which
 * version ran when. Gradle writes the commit into {@code META-INF/build-info.properties}; a build without it, such
 * as a run from the IDE, records {@code unknown}. Tests without a database schema turn it off.
 */
@Component
@ConditionalOnProperty(name = "lanyard.server-start.record", matchIfMissing = true)
class ServerStartLog {

    static final String UNKNOWN = "unknown";

    private static final System.Logger LOG = System.getLogger(ServerStartLog.class.getName());

    private final JdbcClient sql;

    private final Clock clock;

    private final String commit;

    ServerStartLog(JdbcClient sql, Clock clock, ObjectProvider<BuildProperties> build) {
        this.sql = sql;
        this.clock = clock;
        BuildProperties properties = build.getIfAvailable();
        String value = properties == null ? null : properties.get("commit");
        this.commit = value == null || value.isBlank() ? UNKNOWN : value;
    }

    @EventListener(ApplicationReadyEvent.class)
    void record() {
        Instant now = clock.instant();
        sql.sql("INSERT INTO server_start (started_at, commit_hash) VALUES (?, ?)").params(SqlTime.utc(now), commit)
                .update();
        LOG.log(System.Logger.Level.INFO, "Lanyard started from commit {0}", commit);
    }
}
