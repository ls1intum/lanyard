---
name: add-migration
description: Add a backward-compatible Lanyard database migration.
---

Add the next `<number>_<module>_<what>.xml` under `server/src/main/resources/db/changelog/changes` with one changeset whose `id` is the file name without `.xml` and whose `author` is `lanyard`, and include it at the end of `db/changelog/db.changelog-master.xml`. Use Liquibase change types; use `<sql>` only for what they cannot express, such as `CHECK` constraints and partial or expression indexes. Never edit an applied changeset, because Liquibase rejects a changed checksum. Preserve existing data and compatibility with the previous version. Update the matching JPA entity in the module's `internal` package; Hibernate validates the mapping against the schema at start. Run the PostgreSQL integration tests.
