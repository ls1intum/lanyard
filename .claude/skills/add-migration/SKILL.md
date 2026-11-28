---
name: add-migration
description: Add a backward-compatible Lanyard database migration.
---

Add the next `V<number>__<module>_<what>.sql` under `server/src/main/resources/db/migration`. Preserve existing data and compatibility with the previous version. Run the PostgreSQL integration tests.
