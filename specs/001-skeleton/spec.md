# Feature Specification: Skeleton (C0)

**Feature Branch**: `001-skeleton`

**Created**: 2026-11-27

**Status**: Draft

**Input**: MVP.md, building block C0; PROJECT_LAYOUT.md sections 1 to 5 and slice 0.

---

## Summary

One repository holds a server and a client. They build, test and run together in a Docker Compose stack, CI checks every change and publishes the container images, and the React API client is generated from the server's OpenAPI document. An end-to-end stack with a Keycloak test realm, GitHub stubs and a controllable clock lets every later spec test sign-in, GitHub calls and expiry without real TUM accounts or real organizations.

The only screen is an empty page with the Lanyard header. Nothing signs in yet (spec 002) and nothing talks to GitHub yet (spec 003).

Out of scope: deployment onto the VM (TEC-7 decides it separately), backups and monitoring (slice 7), every feature screen.

---

## User Scenarios & Testing *(mandatory)*

The users of this spec are the people who build and run Lanyard.

### User Story 1 — A developer builds and runs Lanyard locally (Priority: P1)

A developer clones the repository and starts the whole stack with the documented commands. The client shows the empty Lanyard page and the server reports that it is healthy.

**Why this priority**: Every later spec builds on a stack that runs.

**Independent Test**: On a fresh clone, run the commands from the README and open the page.

**Acceptance Scenarios**:

1. **Given** a fresh clone with Java, Node.js, pnpm and Docker installed, **When** the developer runs the documented commands, **Then** the proxy, server and database start, and the page shows the Lanyard header in the AET style.
2. **Given** the stack runs, **When** Compose checks the server, **Then** liveness and readiness report `UP`, and the proxy does not forward the health paths.
3. **Given** the stack runs, **When** the developer switches the theme, **Then** the page renders in light and dark mode and the choice is kept per browser.
4. **Given** a required configuration value is missing, **When** the server starts, **Then** it stops with a message that names the value.

---

### User Story 2 — Every change is checked and images are published (Priority: P1)

Every pull request and every push to `main` or a version tag builds, tests and lints the application server and web client. A nightly job scans the lockfiles on `main` with OSV. After the checks pass, the shared Docker workflow builds eligible `lanyard` images from the CI commit and publishes them to the GitHub Container Registry. Images from `main` and version tags carry an artifact attestation.

**Why this priority**: TEC-7 and NFR Maintainability. Coding agents work against these checks from the first commit.

**Independent Test**: Open a pull request with a lint warning and see CI fail. Fix the warning and check the preview image, then merge and check the `main` image.

**Acceptance Scenarios**:

1. **Given** a pull request, **When** CI runs, **Then** it runs the server build (unit, architecture and integration tests, the OpenAPI check, the dependency check), the client checks (format, lint, stylelint, type check, tests, build, API client drift check) and the end-to-end smoke test.
2. **Given** any warning in any of these steps, **When** CI runs, **Then** the build fails.
3. **Given** a green build on `main`, **When** the shared Docker workflow runs, **Then** it publishes native `linux/amd64` and `linux/arm64` images as `main`, `latest` and the full commit SHA. `publish.yml` attests the published digest. Deployment remains separate.
4. **Given** a new advisory for a dependency, **When** the nightly workflow runs, **Then** it fails without a code change.
5. **Given** a successful CI run for a same-repository pull request from an author other than Dependabot, **When** the shared Docker workflow runs, **Then** it publishes the image as `pr-<number>`. CI for fork and Dependabot pull requests runs the checks with a read-only token and skips publication.
6. **Given** a successful CI run for a version tag, **When** the shared Docker workflow runs, **Then** it publishes the exact version tag and full commit SHA. `publish.yml` attests the published digest. `latest` follows successful `main` builds.

---

### User Story 3 — The API client is generated, never written by hand (Priority: P1)

The server build writes `api/openapi.json`. `pnpm generate:api` runs Lanyard's own OpenAPI generator for React and writes `client/src/api/generated/`. CI fails if either file set differs from a fresh generation.

**Why this priority**: TEC-3 and PL-1. A changed API must show up as a diff in the client from the first endpoint on.

**Independent Test**: Change a DTO without regenerating and see CI fail on both drift checks.

**Acceptance Scenarios**:

1. **Given** a controller change, **When** `./gradlew updateApi` runs, **Then** `api/openapi.json` changes, and `./gradlew build` fails until the file is checked in.
2. **Given** a changed `api/openapi.json`, **When** `pnpm generate:api` runs, **Then** `client/src/api/generated/` changes, and the client drift check fails until it is checked in.
3. **Given** the generated client, **When** the client calls the server, **Then** every call goes through `src/api/fetcher.ts`, which later adds the CSRF header and the token refresh (spec 002).

---

### User Story 4 — Tests run without TUM accounts or real GitHub (Priority: P2)

`deploy/compose.test.yaml` starts the server and database with a Keycloak container (test realm with test users), stubs for the GitHub API and a clock that tests can move.

**Why this priority**: NFR Testability. Specs 002 to 006 need these from their first test.

**Independent Test**: Start the test stack, sign in to the Keycloak test realm in the browser, move the clock, and call a stubbed GitHub address.

**Acceptance Scenarios**:

1. **Given** the test stack, **When** a test reads the Keycloak realm, **Then** it holds one user with the role `lanyard-admin` and two without.
2. **Given** the test stack, **When** the server calls the GitHub API base address, **Then** the stubs answer.
3. **Given** the test stack, **When** a test sets the clock forward by 13 months, **Then** the server's `Clock` returns that time, and the clock endpoint does not exist in the production configuration.

---

### User Story 5 — Coding agents find the rules (Priority: P3)

`AGENTS.md` at the root and in `server/` and `client/` describe the commands and rules; a root `CLAUDE.md` imports the root `AGENTS.md`; the first skills and ADR 0001 exist.

**Why this priority**: TEC-10. Cheap now, and every later spec is built with coding agents (TIMELINE.md).

**Independent Test**: Read the files and run each command they name.

**Acceptance Scenarios**:

1. **Given** the repository, **When** an agent opens a file in `server/`, **Then** `server/AGENTS.md` names the modules, the ArchUnit rules, the migration naming, the `Clock` rule and the test commands.
2. **Given** `.claude/skills/`, **When** an agent lists it, **Then** it finds `add-endpoint`, `add-migration` and `add-page`.

---

### Edge Cases

- **A module calls another module's `internal` package.** The ArchUnit test fails the build, even though the modules are still empty.
- **The React generator gets an operation it cannot generate.** Generation fails with a message that names the operation; nothing is half-written.
- **A secret file is missing on start.** The server stops with a message naming the file, never with the secret's value.
- **Ports.** Only the proxy publishes ports in `compose.yaml`; the server and database are reachable only inside the Compose network.
- **The public repository.** No secret and no real personal data is committed: secret placeholders only, sample data only.

---

## Requirements *(mandatory)*

### Functional Requirements

**Repository**

- **FR-001**: The repository MUST follow the layout of PROJECT_LAYOUT.md section 1: `server/`, `client/`, `api/openapi.json`, `deploy/`, `docs/`, `.github/workflows/`, `.claude/skills/`, `AGENTS.md`, `CLAUDE.md`, `README.md`, and the design documents at the root.

**Server**

- **FR-002**: The server MUST build with Gradle (Kotlin DSL) on Java 25 and the Spring Boot 4.1 line, with every version pinned in a version catalog.
- **FR-003**: The server MUST have the seven module packages of PROJECT_LAYOUT.md section 2 (`webapi`, `identity`, `organization`, `access`, `provisioning`, `enforcement`, `platform`), each with an `internal` package, and the ArchUnit test `ArchitectureTests` MUST enforce the five rules of that section from the first commit.
- **FR-004**: Liquibase MUST own the schema (`ddl-auto=validate`), changelogs MUST live in `server/src/main/resources/db/changelog/changes`, follow `<number>_<module>_<what>.xml`, and be included from `db/changelog/db.changelog-master.xml`, and `open-in-view` MUST be off.
- **FR-005**: Every use of the current time MUST go through an injected `java.time.Clock`.
- **FR-006**: `Settings` in `platform` MUST read the configuration values of DESIGN.md DD-38 into validated `@ConfigurationProperties` records at start; a missing or invalid value MUST stop the start with a message that names it.
- **FR-007**: Secrets MUST be read from files under `/run/secrets` through Spring's `configtree:` import, never from environment variables or the image.
- **FR-008**: The server MUST expose `/actuator/health/liveness` and `/actuator/health/readiness`.
- **FR-020**: The server build MUST record the Git commit it was built from in `META-INF/build-info.properties` (`build.commit`; the image build passes it as the `GIT_COMMIT` build argument, and `unknown` when none is given). Every start of the application server MUST append a row with the start time, the version (FR-023) and that commit to the table `server_start`. Added on 2026-12-01.
- **FR-009**: An integration test MUST write the OpenAPI description to `api/openapi.json` (`./gradlew updateApi`), and the build MUST fail when the checked-in file differs.

**Client**

- **FR-010**: The client MUST be a React 19 single-page app built by Vite with TypeScript 6.0 (`strict`, `noUncheckedIndexedAccess`), pnpm 12 and Node.js 26, using `@tumaet/ui-react` and the lint, stylelint and Prettier setup of PROJECT_LAYOUT.md section 3.
- **FR-011**: The client MUST render the Lanyard shell from the mockups (header, skip link, footer, theme switch) with `data-theme` dark mode set before the first paint.
- **FR-012**: `pnpm generate:api` MUST call `./gradlew generateApiClient`, which runs the published React generator on `api/openapi.json` and writes `client/src/api/generated/`; the folder MUST be checked in, formatted and lint-clean, and CI MUST fail on drift.
- **FR-013**: The generated client MUST call the server only through `client/src/api/fetcher.ts`.

**Deployment files and CI**

- **FR-014**: `deploy/compose.yaml` MUST run `proxy` (stock nginx for TLS and rate limits), `server` (the `lanyard` image with the application server and the web client build) and `db` (PostgreSQL 18); only `proxy` publishes ports, and it does not forward `/actuator`, `/test` or `/v3`.
- **FR-015**: `deploy/compose.test.yaml` MUST add a Keycloak container with an imported test realm, GitHub API stubs and a controllable clock, which exists only in the end-to-end profile.
- **FR-016**: `.github/workflows/` MUST hold `ci.yml`, `publish.yml` and `nightly.yml` as described in PROJECT_LAYOUT.md section 4. Lanyard MUST pin its external action and reusable workflow references to commit SHAs. Any warning MUST fail CI.
- **FR-017**: A Playwright smoke test with axe MUST open the empty page in light mode, dark mode and at phone width, and fail on any violation.

**Agent files and records**

- **FR-018**: The repository MUST contain `AGENTS.md` at the root, in `server/` and in `client/`, a root `CLAUDE.md` that only holds `@AGENTS.md`, the skills `add-endpoint`, `add-migration` and `add-page`, and `docs/adr/0001-decisions-before-the-first-commit.md`.
- **FR-021**: `./gradlew build` MUST fail on server code that Spotless would format differently (Eclipse formatter as in ls1intum/Artemis, 120 columns, no wildcard imports) or that breaks the Checkstyle rules in `server/config/checkstyle/` (braces, modifier order, Javadoc on the public top-level types of each module's API package). Added on 2026-12-01.
- **FR-022**: For a stable or prerelease version tag, `publish.yml` MUST build the standalone executable JAR from the tagged commit using the Dockerfile's `jar` stage. It MUST attach `lanyard-<version>.jar` with a `SHA256SUMS` file and a build attestation to the GitHub release of that tag, creating the release if needed. Added on 2026-12-01.
- **FR-023**: `version` in `server/build.gradle.kts` MUST be the one Lanyard version. It MUST reach `build-info.properties` and the OpenAPI description. `./gradlew build` MUST fail when `client/package.json` or `docs/package.json` names another version. CI MUST require the same version in stable and prerelease tags. The web client footer MUST show it with the short commit, linked to the commit on GitHub. Added on 2026-12-01.
- **FR-019**: A Renovate configuration MUST open update pull requests for Gradle, pnpm, Docker images and Actions.

### Key Entities

None. This spec creates no domain tables; its only table, `server_start` (FR-020), records operations data. The configuration model (the values that `Settings` reads) is described in [data-model.md](data-model.md).

---

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A developer gets from a fresh clone to the running stack with at most three documented commands.
- **SC-002**: CI on a pull request runs every check of FR-016 and finishes in under 20 minutes.
- **SC-003**: A controller change without `./gradlew updateApi` and `pnpm generate:api` fails CI on both drift checks.
- **SC-004**: axe reports zero violations on the empty page in light mode, dark mode and at 390 px width.
- **SC-005**: `docker compose -f deploy/compose.yaml config` shows published ports on `proxy` only.
- **SC-006**: A test that moves the clock forward sees the new time in the server within one request.

---

## Constraints

- TEC-1 to TEC-10 of REQUIREMENTS.md: built from scratch, Spring Boot, React with AET's own generator, PostgreSQL, one VM with Docker Compose, jobs in the server process, CI publishes images but does not deploy, `@tumaet/ui-react`, ADRs, agent files.
- The repository is public: no secrets and no real personal data.
- Nothing may depend on Kubernetes, Helm or another orchestrator.

---

## Open Decisions

- **OD-101 — The React generator before Maven Central.** PROJECT_LAYOUT.md section 3 says version 0.1.0 exists but is not yet on GitHub or Maven Central. Default: publish 0.1.0 to Maven Central before this spec starts. If that is not possible in time, the server build resolves it from `mavenLocal()`, and CI builds the generator from its repository at a fixed tag and installs it to the local Maven repository before the server build.
- **OD-102 — GitHub stubs.** Default: WireMock with hand-written mappings taken from GitHub's documentation, replaced by mappings recorded against the staging App once spec 003 checks GITHUB_APP.md section 13.

---

## Assumptions

- The repository `ls1intum/lanyard` exists, and its GitHub Container Registry packages may be created by the workflow's `GITHUB_TOKEN`.
- The developer machines and CI runners have Docker.
- The design documents (REQUIREMENTS.md, DESIGN.md, GITHUB_APP.md, PROJECT_LAYOUT.md, MVP.md, TIMELINE.md) are copied to the repository root, so the links in all specs work.
- The mockups in `mockups/` are the visual reference; their `shell.tsx`, `styles/app-tokens.css` and `shell.css` are the starting point of the client's layout.
