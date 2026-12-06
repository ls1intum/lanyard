# Tasks: TUM Sign-in and GitHub Link (C1)

**Input**: Design documents from `specs/002-tum-sign-in-github-link/`

**Prerequisites**: [plan.md](plan.md) · [spec.md](spec.md) · [research.md](research.md) · [data-model.md](data-model.md) · [contracts/identity-api.yaml](contracts/identity-api.yaml) · [quickstart.md](quickstart.md); spec 001 done.

**Tests**: Requested by DESIGN.md section 12 and PROJECT_LAYOUT.md section 5 (every role against every endpoint); test tasks are included per story.

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup — outside dependencies

- [ ] T001 Ask the ITG for the Keycloak client (test and production), the claim names and the token lifetimes (OD-201, OD-202); record the answer in an ADR `docs/adr/0002-keycloak-claims.md`
- [ ] T002 Register the staging GitHub App per GITHUB_APP.md section 2 (callback `https://<staging-host>/github/callback`), store its client secret as a secret file; check GITHUB_APP.md section 13, item 3
- [ ] T003 [P] Add `keycloak-client-secret`, `github-app-client-secret` and `cookie-signing-key` to `deploy/secrets/README.md` and to the test stack

---

## Phase 2: Foundational — tables and shared parts

- [ ] T004 Write `001_identity_user_account.xml`, `002_identity_linked_account.xml`, `003_platform_audit_event.xml` in `server/src/main/resources/db/changelog/changes/`
- [ ] T005 [P] Create `identity/internal/domain/UserAccount.java`, `LinkedAccount.java`, `AccountProvider.java` and their repositories in `identity/internal/persistence/`
- [ ] T006 [P] Create `platform/AuditLog.java` and `platform/internal/audit/` (entity, repository, service)
- [ ] T007 [P] Create `identity/internal/keycloak/TokenClaims.java` (configured claim names; TUM ID trimmed and lower case) with unit tests
- [ ] T008 [P] Create `identity/internal/service/SignedStateCookie.java` (HMAC-SHA256, 10 minutes) with unit tests for tampering and expiry
- [ ] T009 Create `webapi/internal/security/ProblemDetailsHandler.java` (problem+json with `code`)

---

## Phase 3: US1 — Sign in with the TUM account

- [ ] T010 [US1] Create `identity/internal/keycloak/KeycloakSignIn.java` (authorization URL with state, nonce, PKCE; code exchange; ID token check; refresh; end-session URL)
- [ ] T011 [US1] Create `identity/internal/service/SignInService.java` (find by TUM ID, create, claim placeholder with `PLACEHOLDER_CLAIMED`, update name, email, `lastSignInAt`, role copy) and `identity/Authentication.java`, `identity/UserDirectory.java`
- [ ] T012 [US1] Create `webapi/internal/security/SecurityConfig.java`, `CookieBearerTokenResolver.java`, `TokenCookies.java` (cookies of research.md R2; `401 token_expired`; CSRF; CSP; public paths)
- [ ] T013 [US1] Create `webapi/LoginController.java` (`GET /login`, `GET /login/callback`, `returnTo` check) and `webapi/SessionController.java` (refresh, sign-out)
- [ ] T014 [P] [US1] Create `access/PermissionCheck.java` and `access/internal/service/PermissionService.java` with `isPlatformAdmin()`
- [ ] T015 [US1] Integration tests in `server/src/integrationTest/.../SignInIT.java` against the Keycloak container: first sign-in, placeholder claim (upper-case TUM ID), refresh, sign-out, missing TUM ID claim, bad `returnTo`, CSRF refusal
- [ ] T016 [P] [US1] Client: `client/src/api/fetcher.ts` (CSRF header, single in-flight refresh, retry once), `client/src/session/useSession.ts`, `RequireSignIn.tsx`, header states in `client/src/layout/Header.tsx`

**Checkpoint**: a person signs in and out; the session survives token expiry.

---

## Phase 4: US2 — Link the GitHub account

- [ ] T017 [US2] Create `identity/internal/github/GitHubUserAuthorization.java` (authorize URL, code exchange with PKCE and client secret, `GET /user`, token revocation)
- [ ] T018 [US2] Create `identity/internal/service/GitHubLinkService.java` (refuse a second link, refuse a taken account, store, publish `GitHubAccountLinked`, audit `GITHUB_LINKED`) and `identity/IdentityEvents.java`
- [ ] T019 [US2] Create `webapi/GitHubLinkController.java` (`POST /api/me/github/link`, `GET /github/callback` with the user from the `lanyard_gh_link` cookie, redirects of the contract)
- [ ] T020 [US2] Contract tests with WireMock in `server/src/integrationTest/.../GitHubLinkIT.java`: link, second link `409`, taken account, cancel, state mismatch, token revoked, GitHub down; a test that a GitHub ID sent by the client is ignored

**Checkpoint**: the TUM-to-GitHub mapping exists and is permanent.

---

## Phase 5: US3 and US5 — Picture and setup checklist

- [ ] T021 [US3] Create `webapi/MeController.java` (`GET /api/me` with open steps and roles; `PUT /api/me/picture-confirmation`)
- [ ] T022 [US3] Integration tests for `GET /api/me` and the picture confirmation as anonymous, `student1` (linked and not) and `admin1`
- [ ] T023 Run `./gradlew updateApi` and `pnpm generate:api`
- [ ] T024 [P] [US5] Client: `client/src/features/landing/LandingPage.tsx` from `mockups/src/pages/index.tsx`
- [ ] T025 [US5] Client: `client/src/features/account/SetupPage.tsx` from `mockups/src/pages/setup.tsx` (two steps, picture from `avatars.githubusercontent.com`, link outcomes); component test with axe

---

## Phase 6: US4 — Platform admin

- [ ] T026 [US4] Integration test: `admin1` gets `roles.platformAdmin: true` and the role copy; after the role is removed and the token refreshed, `false`

---

## Phase 7: Polish

- [ ] T027 End-to-end test `client/e2e/sign-in-and-link.spec.ts`: sign-in, link, picture, sign-out, cookies not readable; axe on `/` and `/setup`
- [ ] T028 [P] Update `docs/user/` (sign in, link GitHub: the link is permanent, picture) and `server/AGENTS.md` (identity module)
- [ ] T029 Run [quickstart.md](quickstart.md), including scenario 6 on the staging App

---

## Dependencies & Execution Order

- T001 and T002 have lead time; start them on day one. T015 can run against the test realm before the ITG answers; only the claim names may change.
- Phase 2 blocks everything. US1 blocks US2 (the link needs a signed-in user). US3 needs US2. US4 needs only US1.
- Client tasks T016, T024 and T025 can run in parallel with the server tasks of the same phase once T023 has generated the client.

## Implementation Strategy

US1 and US2 are the core of the TUM-to-GitHub mapping; finish them first. TIMELINE.md gives this spec about 7 hours (C1 without the maintainer appointments, which moved to spec 004 because they need projects).
