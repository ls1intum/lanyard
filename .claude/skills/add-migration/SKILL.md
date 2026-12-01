---
name: add-migration
description: Add a backward-compatible Lanyard database migration.
---

Add the next `V<number>__<module>_<what>.sql` under `server/src/main/resources/db/migration`. Preserve existing data and compatibility with the previous version. Update the matching JPA entity in the module's `internal` package; Hibernate validates the mapping against the schema at start. Run the PostgreSQL integration tests.
