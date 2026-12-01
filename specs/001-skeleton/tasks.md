# Tasks: Skeleton (C0)

**Input**: Design documents from `specs/001-skeleton/`

**Prerequisites**: [plan.md](plan.md) · [spec.md](spec.md) · [research.md](research.md) · [data-model.md](data-model.md) · [contracts/commands.md](contracts/commands.md) · [quickstart.md](quickstart.md)

**Tests**: The architecture test, the OpenAPI drift test and the end-to-end smoke test are part of the feature itself (FR-003, FR-009, FR-017).

**Format**: `[ID] [P?] [Story?] Description with file path`
- **[P]**: can run in parallel (different files, no unmet dependencies)
- **[Story]**: user story label (US1–US5); omitted for setup and polish tasks

---

## Phase 1: Setup

- [ ] T001 Copy the design documents (REQUIREMENTS.md, DESIGN.md, GITHUB_APP.md, PROJECT_LAYOUT.md, MVP.md, TIMELINE.md, ITG_ABSTIMMUNG.md) and `docs/diagrams/` to the repository root, so the links in the specs work
- [ ] T002 Resolve OD-101: make `de.tum.cit.aet:openapi-generator-react:0.1.0` available (Maven Central, or a CI step that builds it into `mavenLocal()`)
- [ ] T003 [P] Create `.gitignore`, `README.md` (what Lanyard is, the three start commands) and `renovate.json`

---

## Phase 2: Foundational — server

- [ ] T004 Create the Gradle project: `server/settings.gradle.kts`, `server/build.gradle.kts`, `server/gradle/libs.versions.toml` with the versions of PROJECT_LAYOUT.md section 8, checked again today
- [ ] T005 Create `LanyardApplication.java` and the seven module packages with `package-info.java` and `internal/` in `server/src/main/java/de/tum/cit/aet/lanyard/`
- [ ] T006 [US1] Write `server/src/test/java/de/tum/cit/aet/lanyard/ArchitectureTests.java` with the five rules and the dependency table of PROJECT_LAYOUT.md section 2
- [ ] T007 [P] [US1] Create `platform/internal/time/ClockConfig.java` (system UTC clock; `MutableClock` and `TestClockController` in the `e2e` profile)
- [ ] T008 [P] [US1] Create `platform/Settings.java` and `platform/internal/settings/LanyardProperties.java` with the keys and validation of [data-model.md](data-model.md)
- [ ] T009 [US1] Write `server/src/main/resources/application.yaml` (Flyway, `ddl-auto=validate`, `open-in-view=false`, `configtree:` import, actuator health groups, the `lanyard.*` defaults)
- [ ] T010 [US1] Add a test that the server refuses to start without `lanyard.access.conduct-source-url`, and one that `/test/clock` does not exist outside the `e2e` profile

---

## Phase 3: US3 — Generated API client

- [ ] T011 [US3] Write `server/src/integrationTest/java/.../OpenApiDocumentIT.java` and the Gradle tasks `updateApi` (write) and the compare step in `check`
- [ ] T012 [US3] Add the Gradle task `generateApiClient` (OpenAPI Generator with the React generator, output `client/src/api/generated/`)
- [ ] T013 [US3] Create the client project: `client/package.json`, `.nvmrc`, `tsconfig.json`, `vite.config.ts` (with the dev proxy), `eslint.config.js`, `stylelint.config.mjs`, `.prettierrc`, copied from the library repository's setup
- [ ] T014 [US3] Add `pnpm generate:api`; generate once; write `client/src/api/fetcher.ts` with `configureApi`

---

## Phase 4: US1 — The empty page

- [ ] T015 [P] [US1] Move `mockups/src/shell.tsx` to `client/src/layout/` (AppShell, Header, Footer, SkipLink, ThemeSwitch) and the stylesheets to `client/src/styles/`
- [ ] T016 [P] [US1] Copy `mockups/assets/icons` to `client/src/icons/` with the `Icon` component
- [ ] T017 [US1] Write `client/index.html` (inline theme script), `client/src/main.tsx` (library stylesheet, tokens, router, query client) and `client/src/features/landing/LandingPage.tsx`

---

## Phase 5: US4 — Compose stacks

- [ ] T018 [P] [US4] Write `server/Dockerfile` and `client/Dockerfile` with `client/nginx.conf` (static files, fallback, forwarding, restricted metrics path)
- [ ] T019 [US4] Write `deploy/compose.yaml` (proxy, server, db; secrets; health checks) and `deploy/secrets/README.md`
- [ ] T020 [P] [US4] Write `deploy/test/keycloak/lanyard-test-realm.json` (client `lanyard`, role `lanyard-admin`, users `admin1`, `student1`, `student2` with TUM ID attributes)
- [ ] T021 [P] [US4] Write the first WireMock mappings in `deploy/test/github-stubs/mappings/` (`GET /orgs/{org}`, `GET /user`, `POST /app/installations/{id}/access_tokens`)
- [ ] T022 [US4] Write `deploy/compose.test.yaml` (server in the `e2e` profile, db, Keycloak, WireMock)

---

## Phase 6: US2 — CI

- [ ] T023 [US2] Write `.github/workflows/ci.yml` (server build, web client checks, drift check, OSV scan and end-to-end smoke). Call the pinned shared Docker workflow from the same run after the checks pass for eligible builds.
- [ ] T024 [P] [US2] Write `.github/workflows/publish.yml` to attest main and version-tag images and attach versioned JARs, as described in PROJECT_LAYOUT.md section 4.
- [ ] T025 [P] [US2] Write `.github/workflows/nightly.yml` (dependency check on `main`)
- [ ] T026 [US2] Write `client/e2e/smoke.spec.ts` (empty page, axe in light, dark and 390 px)

---

## Phase 7: US5 — Agent files

- [ ] T027 [P] [US5] Write `AGENTS.md` (root), `server/AGENTS.md`, `client/AGENTS.md` (builds on `mockups/AGENTS.md`) and `CLAUDE.md` (`@AGENTS.md`)
- [ ] T028 [P] [US5] Write the skills `.claude/skills/add-endpoint/SKILL.md`, `add-migration/SKILL.md`, `add-page/SKILL.md`
- [ ] T029 [P] [US5] Write `docs/adr/0001-decisions-before-the-first-commit.md`

---

## Phase 8: Polish

- [ ] T030 Run [quickstart.md](quickstart.md) end to end
- [ ] T031 Push, check that CI is green, and verify preview tags, main and version image attestations, and versioned JAR attachments.

---

## Dependencies & Execution Order

- Phase 1 first (T002 blocks T012).
- Phase 2 blocks everything after it.
- Phase 3 (US3) needs T004 to T009; Phase 4 (US1 client) needs T013.
- Phase 5 needs Phases 2 to 4.
- Phase 6 needs Phase 5 (the end-to-end job uses the Compose test stack).
- Phase 7 can run in parallel with Phases 3 to 6.

## Implementation Strategy

Get the server and client building locally (Phases 2 to 4) before CI, so the first CI run is green. TIMELINE.md estimates 9 hours for this spec; the React generator (T002) is the main risk, and a first version that covers only what this spec needs is enough.
