# Server

- Java 25, Spring Boot, PostgreSQL 18. Liquibase owns the schema (`src/main/resources/db/changelog`).
- Access tables through JPA entities and Spring Data repositories, both package-private in the owning module's `internal` package. Prefer derived queries, then JPQL. Use native SQL only where JPQL cannot express it, such as `INSERT ... ON CONFLICT` or advisory locks, and say why in a comment. Exchange typed records across modules, never entities.
- Inject `Clock`. Use Europe/Berlin calendar dates for access periods.
- Keep domain updates and queued GitHub changes in the same transaction. Test state transitions and retries against PostgreSQL.
- Export contract changes with `./gradlew updateApi`.
- Format with `./gradlew spotlessApply` before building; the build fails on formatting drift, wildcard imports, package-qualified class names where an import would do, and Checkstyle rules (`config/`). Public top-level types in a module's API package need a Javadoc sentence.
