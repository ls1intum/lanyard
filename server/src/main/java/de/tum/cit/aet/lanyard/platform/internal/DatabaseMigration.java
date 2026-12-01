package de.tum.cit.aet.lanyard.platform.internal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import org.flywaydb.core.Flyway;

/** Runs once with the migration credentials before the production application starts. */
public final class DatabaseMigration {

    private DatabaseMigration() {
    }

    public static void main(String[] args) throws IOException {
        String url = Objects.requireNonNull(System.getenv("SPRING_DATASOURCE_URL"),
                "SPRING_DATASOURCE_URL is required");
        String password = Files.readString(Path.of("/run/secrets/db-migration-password")).stripTrailing();
        Flyway.configure().dataSource(url, "lanyard_migrator", password).load().migrate();
    }
}
