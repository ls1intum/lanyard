# Server

- Java 25, Spring Boot, PostgreSQL 18. Flyway owns the schema.
- Keep module-owned queries in `internal`. Exchange typed records across modules.
- Inject `Clock`. Use Europe/Berlin calendar dates for access periods.
- Keep domain updates and queued GitHub changes in the same transaction. Test state transitions and retries against PostgreSQL.
- Export contract changes with `./gradlew updateApi`.
- Format with `./gradlew spotlessApply` before building; the build fails on formatting drift, wildcard imports and Checkstyle rules (`config/`). Public top-level types in a module's API package need a Javadoc sentence.
