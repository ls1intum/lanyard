package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;

/** Spec 001 FR-020: every start of the application server is recorded with the commit it was built from. */
class ServerStartIntegrationTest extends ServerIntegration {

    @Autowired
    BuildProperties build;

    @Test
    void startRecordsTheBuildCommit() {
        String commit = build.get("commit");
        assertThat(commit).as("Gradle writes the commit into build-info.properties").isNotBlank();

        var latest = sql.sql("SELECT started_at, commit_hash FROM server_start ORDER BY id DESC LIMIT 1")
                .query((row, index) -> new Object[] { row.getObject("started_at", OffsetDateTime.class),
                        row.getString("commit_hash") })
                .single();
        assertThat(latest[0]).isNotNull();
        assertThat(latest[1]).isEqualTo(commit);
    }
}
