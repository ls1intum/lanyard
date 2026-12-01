package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;
import java.time.Instant;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Records every start of the application server with the version and commit it was built from, so operators can tell
 * which build ran when. Gradle writes both into {@code META-INF/build-info.properties}; a build without it, such as a
 * run from the IDE, records {@code unknown}. Tests without a database schema turn it off.
 */
@Component
@ConditionalOnProperty(name = "lanyard.server-start.record", matchIfMissing = true)
class ServerStartLog {

    static final String UNKNOWN = "unknown";

    private static final System.Logger LOG = System.getLogger(ServerStartLog.class.getName());

    private final ServerStartRepository starts;

    private final Clock clock;

    private final String version;

    private final String commit;

    ServerStartLog(ServerStartRepository starts, Clock clock, ObjectProvider<BuildProperties> build) {
        this.starts = starts;
        this.clock = clock;
        BuildProperties properties = build.getIfAvailable();
        this.version = known(properties == null ? null : properties.getVersion());
        this.commit = known(properties == null ? null : properties.get("commit"));
    }

    private static String known(String value) {
        return value == null || value.isBlank() || "unspecified".equals(value) ? UNKNOWN : value;
    }

    @EventListener(ApplicationReadyEvent.class)
    void record() {
        Instant now = clock.instant();
        starts.save(new ServerStart(now, version, commit));
        LOG.log(System.Logger.Level.INFO, "Lanyard {0} started from commit {1}", version, commit);
    }
}
