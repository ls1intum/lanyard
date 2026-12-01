# 0001. MVP architecture

**Status** Accepted for the MVP.

[Design decisions](../../DESIGN.md#2-design-decisions) and the [project layout](../../PROJECT_LAYOUT.md#8-decisions) record the deployment, module, and client choices. The six [specs](../../specs/README.md) define MVP scope and defaults.

The server uses Spring JDBC for module data. PostgreSQL constraints and row locks are visible in the queries that need them, including decisions, expiry, and the outbox. Flyway owns the schema. HTTP tests use a real PostgreSQL instance and local provider stubs.

The API is exported from Spring MVC, then the pinned TUM React generator produces models, fetch operations, and TanStack Query hooks. The client uses TUM AET UI.
