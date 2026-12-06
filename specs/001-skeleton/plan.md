# Implementation Plan: Skeleton (C0)

**Branch**: `001-skeleton` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

Set up the repository so that every later spec only adds features: a Spring Boot server with the seven module packages and the ArchUnit rules, Liquibase, the `Clock` and the `Settings`; a React client on `@tumaet/ui-react` with the Lanyard shell; the generated API client; the Compose stacks for production and for end-to-end tests; the three CI workflows; and the agent files.

---

## Technical Context

**Language/Version**: Java 25 (server), TypeScript 6.0 (client)

**Primary Dependencies**:
- Server: Spring Boot 4.1 (web, security, data JPA, validation, actuator), Liquibase, springdoc-openapi, PostgreSQL driver
- Client: React 19, Vite 8, React Router 8, TanStack Query 5, `@tumaet/ui-react`
- Build: Gradle 9 with a version catalog; pnpm 12; OpenAPI Generator 7.18 with `de.tum.cit.aet:openapi-generator-react`

**Storage**: PostgreSQL 18

**Testing**: JUnit, AssertJ, ArchUnit, Testcontainers (server); Vitest, Testing Library, axe-core (client); Playwright with `@axe-core/playwright` (end to end)

**Target Platform**: one Linux VM with Docker Compose; browsers on desktop and phone

**Project Type**: web application (server + client in one repository)

**Constraints**: no secrets in the public repository; secrets as files; warnings fail CI; nothing deploys from CI

**Scale/Scope**: no domain code; about 60 files of setup

---

## Constitution Check

The repository has no spec-kit constitution yet. The gates are the rules that DESIGN.md and PROJECT_LAYOUT.md set for every change:

- Module boundaries of DESIGN.md section 5, enforced by ArchUnit ✅ (set up here, empty modules)
- GitHub is changed only through provisioning ✅ (no GitHub code in this spec)
- No role checks in controllers ✅ (no controllers yet; rule 4 is active)
- State, not schedules, drives jobs ✅ (no jobs yet)
- Every screen passes axe in light, dark and phone width ✅ (smoke test)

---

## Project Structure

### Documentation (this feature)

```text
specs/001-skeleton/
├── spec.md              feature specification
├── plan.md              this file
├── research.md          decisions
├── data-model.md        the configuration model
├── quickstart.md        validation guide
├── contracts/
│   └── commands.md      commands, Compose services and CI checks
├── checklists/
│   └── requirements.md  spec quality checklist
└── tasks.md             task list
```

### Source Code (repository root)

```text
server/
├── build.gradle.kts, settings.gradle.kts, gradle/libs.versions.toml     NEW
├── Dockerfile                                                            NEW
├── AGENTS.md                                                             NEW
└── src/
    ├── main/java/de/tum/cit/aet/lanyard/
    │   ├── LanyardApplication.java                                       NEW
    │   ├── webapi/package-info.java          (+ internal/)               NEW
    │   ├── identity/package-info.java        (+ internal/)               NEW
    │   ├── organization/package-info.java    (+ internal/)               NEW
    │   ├── access/package-info.java          (+ internal/)               NEW
    │   ├── provisioning/package-info.java    (+ internal/)               NEW
    │   ├── enforcement/package-info.java     (+ internal/)               NEW
    │   └── platform/
    │       ├── Settings.java                                             NEW  AccessSettings, RetentionSettings records
    │       └── internal/
    │           ├── settings/LanyardProperties.java                       NEW  @ConfigurationProperties, validated
    │           └── time/ClockConfig.java                                 NEW  Clock bean; MutableClock in the e2e profile
    ├── main/resources/
    │   ├── application.yaml                                              NEW  DD-38 values, configtree import
    │   └── db/changelog/                                                 NEW  master changelog only
    ├── test/java/.../ArchitectureTests.java                              NEW  the five rules
    └── integrationTest/java/.../OpenApiDocumentIT.java                   NEW  writes api/openapi.json

client/
├── package.json, pnpm-lock.yaml, .nvmrc, vite.config.ts, tsconfig.json   NEW
├── eslint.config.js, stylelint.config.mjs, .prettierrc                   NEW  from the library
├── index.html                                                            NEW  inline theme script
├── Dockerfile, nginx.conf                                                NEW  proxy image
├── AGENTS.md                                                             NEW
├── e2e/smoke.spec.ts                                                     NEW  axe in light, dark, phone
└── src/
    ├── main.tsx                                                          NEW
    ├── api/generated/                                                    GENERATED, checked in
    ├── api/fetcher.ts                                                    NEW
    ├── layout/ (Header, Footer, SkipLink, ThemeSwitch, AppShell)         NEW  from mockups/src/shell.tsx
    ├── features/landing/LandingPage.tsx                                  NEW  empty page
    ├── styles/app-tokens.css, shell.css                                  NEW  from the mockups
    └── icons/                                                            NEW  from mockups/assets/icons

api/openapi.json                                                          GENERATED
deploy/compose.yaml, compose.test.yaml, proxy/, secrets/README.md         NEW
deploy/test/keycloak/lanyard-test-realm.json                              NEW
deploy/test/github-stubs/mappings/                                        NEW
.github/workflows/ci.yml, publish.yml, nightly.yml                        NEW
renovate.json                                                             NEW
AGENTS.md, CLAUDE.md, README.md                                           NEW
.claude/skills/add-endpoint/, add-migration/, add-page/                   NEW
docs/adr/0001-decisions-before-the-first-commit.md                        NEW
```

**Structure Decision**: one repository with `server/` and `client/` (PROJECT_LAYOUT.md section 1, DD-25). The client image is the proxy image (nginx with the Vite build), so Compose has three containers.

---

## Implementation Phases

### Phase A — Server skeleton

1. Gradle project with the version catalog; pin the versions of PROJECT_LAYOUT.md section 8 ("Versions checked on 2026-11-04"), checked again on the day of the first commit.
2. The seven module packages, each with `package-info.java` and an empty `internal` package.
3. `ArchitectureTests` with the five rules of PROJECT_LAYOUT.md section 2; the allowed dependencies per module as a table in the test.
4. `ClockConfig`: a `Clock.systemUTC()` bean; in the `e2e` profile a `MutableClock` and a test-only controller `POST /test/clock` (`research.md` R3).
5. `LanyardProperties` with `AccessSettings` and `RetentionSettings` (see [data-model.md](data-model.md)); `Settings` exposes them as records.
6. Liquibase with a master changelog that includes nothing yet; `ddl-auto=validate`; `open-in-view=false`; `configtree:/run/secrets/` import.
7. Actuator health groups for liveness and readiness.
8. `OpenApiDocumentIT` writes `api/openapi.json`; the Gradle task `updateApi` runs it; `check` compares the file.

### Phase B — Client skeleton

9. Vite project with the TypeScript, ESLint, stylelint and Prettier configuration of the library repository (PROJECT_LAYOUT.md section 3, "Tooling").
10. Move the shell from the mockups: `shell.tsx` → `layout/`, `styles/app-tokens.css` and `shell.css` → `styles/`, the icons → `icons/`.
11. Router (data mode) with one lazy route `/` showing the empty landing page; TanStack Query provider.
12. `fetcher.ts` with `configureApi` (base path `/api`, `credentials: 'same-origin'`).

### Phase C — Generated API client

13. Gradle task `generateApiClient`: OpenAPI Generator with the React generator on `api/openapi.json`, output `client/src/api/generated/` (OD-101 for where the generator comes from).
14. `pnpm generate:api` calls it; Prettier formats the output; `pnpm lint` and `pnpm typecheck` include it.

### Phase D — Compose stacks

15. `server/Dockerfile` (layered Spring Boot jar on a JRE 25 base) and `client/Dockerfile` (Vite build in nginx).
16. `deploy/compose.yaml`: `proxy`, `server`, `db`; only `proxy` publishes 80 and 443; health checks; secrets as Compose secrets.
17. `deploy/compose.test.yaml`: Keycloak with `lanyard-test-realm.json` (three users, one with `lanyard-admin`), WireMock with `github-stubs/mappings`, the server in the `e2e` profile pointing its GitHub base URL at WireMock.

### Phase E — CI, agent files and records

18. `ci.yml`, `publish.yml` and `nightly.yml` as in PROJECT_LAYOUT.md section 4; actions pinned to SHAs; `--warning-mode=fail` for Gradle and `--max-warnings=0` for ESLint.
19. `renovate.json`.
20. `AGENTS.md` (root, server, client), `CLAUDE.md`, the three skills, ADR 0001, README with the three commands.
21. Playwright smoke test with axe.

---

## Open Decisions to Resolve Before or During Implementation

| ID | Decision needed | Default if unresolved |
|---|---|---|
| OD-101 | Where the React generator comes from before it is on Maven Central | Build it from its repository at a fixed tag into `mavenLocal()` in CI |
| OD-102 | GitHub stubs | WireMock with hand-written mappings, replaced by recordings from the staging App |

---

## Complexity Tracking

No deviations. The only extra moving part is the test-only clock endpoint, which exists only in the `e2e` profile and is covered by a test that the production configuration does not register it.
