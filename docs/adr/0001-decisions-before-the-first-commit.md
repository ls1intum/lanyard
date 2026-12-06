# 0001. MVP architecture

**Status** Accepted for the MVP.

The design decisions (section 2 of the *Design* page) and the layout decisions (section 8 of the *Project layout* page) in the [Lanyard collection in Outline](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D) record the deployment, module, and client choices. The six [specs](../../specs/README.md) define MVP scope and defaults.

The server uses Spring JDBC for module data. PostgreSQL constraints and row locks are visible in the queries that need them, including decisions, expiry, and the outbox. Liquibase owns the schema. HTTP tests use a real PostgreSQL instance and local provider stubs.

The API is exported from Spring MVC, then the pinned TUM React generator produces models, fetch operations, and TanStack Query hooks. The client uses TUM AET UI.
