# Research: Skeleton (C0)

**Feature**: `specs/001-skeleton`
**Date**: 2026-11-27

The technical context comes from PROJECT_LAYOUT.md and DESIGN.md section 2; nothing was left to clarify. The decisions below are the ones this spec has to make in detail.

---

## R1 — Module rules from the first commit

**Decision**: The seven packages and `ArchitectureTests` exist before any domain code, with the allowed dependencies of PROJECT_LAYOUT.md section 2 as a table inside the test.

**Rationale**: A rule added after the code exists finds violations that are expensive to undo. Empty packages cost nothing.

**Alternatives considered**: Spring Modulith (dropped in PROJECT_LAYOUT.md section 8: one more dependency for rules that a few tests express).

---

## R2 — How the OpenAPI document and the client stay in step

**Decision**: springdoc generates the document at runtime; an integration test starts the server, reads `/v3/api-docs` and writes `api/openapi.json`. `./gradlew updateApi` runs that test in write mode; `./gradlew check` runs it in compare mode. `./gradlew generateApiClient` runs OpenAPI Generator with the React generator on the checked-in file.

**Rationale**: The document is what the server really serves, and the client is generated from the checked-in file, so both drift checks look at the same file.

**Alternatives considered**: the springdoc Gradle plugin (starts the app in a forked process; slower and harder to keep in the test profile); generating the client straight from the running server (no reviewable file).

---

## R3 — A clock that tests can move

**Decision**: A `Clock` bean everywhere. In the `e2e` profile it is a `MutableClock` (a small class in `platform.internal.time`) and a controller `POST /test/clock` sets or shifts it. The controller is annotated `@Profile("e2e")`; a test checks that it does not exist without the profile.

**Rationale**: Expiry (spec 006) and the 12-month end date (spec 005) must be tested end to end without waiting (NFR Testability, DESIGN.md section 12).

**Alternatives considered**: a time-shifting JVM agent (affects every library, also TLS and token validation); shifting the system clock of the container (affects Keycloak tokens too).

---

## R4 — Keycloak for tests

**Decision**: A Keycloak container in `compose.test.yaml` and in the integration tests (Testcontainers), importing `deploy/test/keycloak/lanyard-test-realm.json`: a confidential client `lanyard`, a client role `lanyard-admin`, and three users (`admin1` with the role, `student1` and `student2` without), each with a TUM-ID-like attribute mapped into the token.

**Rationale**: Login-dependent flows must run without TUM accounts (NFR Testability). The claim names are still open with the ITG (spec 002, OD-201), so the test realm maps them to the configured names.

---

## R5 — GitHub stubs

**Decision**: A WireMock container with mappings for the calls in GITHUB_APP.md section 6 that the MVP uses. The server's GitHub base URL is a configuration value, pointed at WireMock in the `e2e` profile and in the contract tests.

**Rationale**: Tests never use real organizations (DESIGN.md section 12). Mappings recorded from the staging App replace the hand-written ones in spec 003 (OD-102).

---

## R6 — Secrets

**Decision**: `spring.config.import=optional:configtree:/run/secrets/`. Compose mounts each secret as a file. `deploy/secrets/README.md` lists the expected file names; the repository holds no values.

**Rationale**: DESIGN.md section 4 and PROJECT_LAYOUT.md section 2: secrets never in environment variables or the image.

---

## R7 — Two Dockerfiles, three containers

**Decision**: `server/Dockerfile` builds the server image; `client/Dockerfile` builds an nginx image with the Vite build and the proxy configuration, which is the `proxy` container.

**Superseded on 2026-11-30**: the root `Dockerfile` builds one `lanyard` image with the application server and the web client build; a stock nginx container only terminates TLS and rate-limits (DESIGN.md DD-27).

**Rationale**: PROJECT_LAYOUT.md section 4. One container fewer than a separate static file server, and the proxy configuration ships with the client it serves.
