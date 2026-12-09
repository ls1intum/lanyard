# Implementation Plan: TUM Sign-in and GitHub Link (C1)

**Branch**: `002-tum-sign-in-github-link` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

The application server runs the Keycloak sign-in and stores the access and refresh tokens in `HttpOnly` cookies. Identity validates the access token and its account binding when a request uses the access cookie. Spring Security enforces the request rules without an HTTP session and supplies the validated caller to controllers. Identity owns users and linked accounts. The GitHub link uses the Lanyard GitHub App's user authorization flow, reads `GET /user` once and revokes the token. `GET /api/me` combines Identity's profile with the roles from Access. Platform Services gets its `AuditLog`.

---

## Technical Context

**Language/Version**: Java 25, TypeScript 6.0

**Primary Dependencies**:
- Application server uses Spring Security 7 for request authorization and JWT decoding, Spring `RestClient` for token exchanges, and Spring Security's cookie CSRF token repository (FR-008).
- Client: React Router 8 (route guard), TanStack Query 5 (`GET /api/me` is the session), the generated API client

**Storage**: PostgreSQL 18; tables `user_account`, `linked_account`, `audit_event`

**Testing**: unit tests for TUM ID normalization, `returnTo` checks and the signed cookie; integration tests with Testcontainers PostgreSQL and the Keycloak container; WireMock for GitHub's OAuth endpoints and `GET /user`; Playwright for the full sign-in and link

**Constraints**: no HTTP session; no GitHub token stored; no client-supplied identity; every state-changing call with CSRF

**Scale/Scope**: 8 endpoints, 3 tables, 2 client pages and the header

---

## Constitution Check

No constitution yet; the gates of DESIGN.md and PROJECT_LAYOUT.md:

- Identity talks to GitHub directly only for the sign-in that links the account (ArchUnit rule 3 exception `identity.internal.github`) ✅
- Identity calls neither Organization Management nor Access Management; `GET /api/me` is assembled in `webapi` ✅
- No role checks in controllers; `PermissionCheck` in `access` ✅
- Secrets as files (`keycloak-client-secret`, `github-app-client-secret`, `cookie-signing-key`) ✅

---

## Project Structure

### Documentation (this feature)

```text
specs/002-tum-sign-in-github-link/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/identity-api.yaml
└── checklists/requirements.md
```

### Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── webapi/
│   └── internal/
│       ├── ApiSecurity.java                 security filter chain, cookie authentication, CSRF and CSP
│       ├── SessionCookies.java              reads, signs, writes and clears session cookies
│       ├── ApiErrors.java                   problem+json with a stable code
│       ├── SessionController.java           sign-in, callbacks, session refresh and sign-out
│       └── MeController.java                profile, start GitHub link and confirm picture
├── identity/
│   ├── Authentication.java                  NEW  current user, token claims, isPlatformAdmin()
│   ├── UserDirectory.java                   NEW  find users, find by TUM ID, create placeholder (used by 004)
│   ├── IdentityEvents.java                  NEW  GitHubAccountLinked record
│   └── internal/
│       ├── domain/UserAccount.java, LinkedAccount.java, AccountProvider.java      NEW
│       ├── persistence/UserAccountRepository.java, LinkedAccountRepository.java   NEW
│       ├── keycloak/KeycloakSignIn.java     NEW  authorize URL, code exchange, refresh, end-session URL
│       ├── keycloak/TokenClaims.java        NEW  configured claim names, TUM ID normalization
│       ├── github/GitHubUserAuthorization.java  NEW  authorize URL, code exchange, GET /user, revoke
│       ├── service/SignInService.java       NEW  find, create or claim the user; role copy
│       ├── service/GitHubLinkService.java   NEW  store the link once; publish the event
│       └── service/SignedStateCookie.java   NEW  HMAC-signed, short-lived state cookies
├── access/
│   ├── PermissionCheck.java                 NEW  isPlatformAdmin(); more checks in 004 and 005
│   └── internal/service/PermissionService.java  NEW
└── platform/
    ├── AuditLog.java                        NEW  record(AuditEntry)
    └── internal/audit/AuditEventEntity.java, AuditEventRepository.java, AuditLogService.java  NEW

server/src/main/resources/db/changelog/changes/
├── 001_identity_user_account.xml          NEW
├── 002_identity_linked_account.xml        NEW
└── 003_platform_audit_event.xml           NEW

client/src/
├── api/fetcher.ts                           MODIFY  CSRF header, one refresh at a time, retry once
├── session/useSession.ts, RequireSignIn.tsx NEW     GET /api/me as the session; redirect to /login
├── layout/Header.tsx                        MODIFY  sign-in and user menu
├── features/landing/LandingPage.tsx         MODIFY  from mockups/src/pages/index.tsx
└── features/account/SetupPage.tsx           NEW     from mockups/src/pages/setup.tsx
```

**Structure Decision**: The login and GitHub callback controllers live in `webapi` like every controller; the protocol work (Keycloak, GitHub user authorization) lives in `identity.internal`. The webhook controller in spec 003 is the only controller outside `webapi`.

---

## Implementation Phases

### Phase A — Tables and identity domain

1. Changelogs 001 to 003 ([data-model.md](data-model.md)).
2. `UserAccount`, `LinkedAccount`, repositories; `TokenClaims` with normalization (trim, lower case).
3. `AuditLog` and its entity.

### Phase B — Keycloak sign-in and session

4. `SignedStateCookie`: HMAC-SHA256 over the JSON payload with `cookie-signing-key`; 10-minute expiry; `SameSite=Lax`; path `/login` for Keycloak, `/github` for GitHub.
5. `KeycloakSignIn`: authorization URL with `state`, nonce and PKCE (S256); code exchange as a confidential client; ID token check (nonce); refresh; end-session URL.
6. `LoginController`: `GET /login` sets the state cookie and redirects; `GET /login/callback` checks it, exchanges the code, calls `SignInService`, sets the token cookies, redirects to `returnTo`.
7. `ApiSecurity` configures the stateless Spring Security filter chain and the public routes. Spring Security's CSRF filter compares the CSRF cookie and header before writes are authenticated. The cookie filter passes the verified caller to Spring Security and returns `401 token_expired` for expired access tokens, including on public catalog reads. Refresh and sign-out validate CSRF and use the refresh cookie after access expires (FR-006 to FR-009).
8. `SessionController`: refresh and sign-out.

### Phase C — GitHub link and picture

9. `GitHubUserAuthorization`: authorization URL (`allow_signup=false`, `prompt=select_account`, PKCE), code exchange with the client secret, `GET /user`, `DELETE /applications/{client_id}/token`.
10. `GitHubLinkService`: refuse if the user has a link (`409 github_already_linked`); refuse if the GitHub ID is linked to someone else (`github_account_taken`); store; publish `GitHubAccountLinked`; audit `GITHUB_LINKED`.
11. `GitHubLinkController`: `POST /api/me/github/link` returns the URL and sets the state cookie; `GET /github/callback` identifies the user from that cookie (the `Strict` token cookies are not sent on this cross-site redirect), links, and redirects to `/setup?github=<outcome>`. Without the access cookie it first sends the web client, whose `github/callback` route reloads the callback with `resume=true` (research R2).
12. `MeController`: `GET /api/me` (profile from `Authentication` and `UserDirectory`, roles from `PermissionCheck`, open steps), `PUT /api/me/picture-confirmation`.

### Phase D — Client

13. `fetcher.ts` sends `X-CSRF-TOKEN` from the `__Host-lanyard_csrf` cookie, performs a single in-flight refresh, and retries once.
14. `useSession` and `RequireSignIn`; header states.
15. `LandingPage` and `SetupPage` from the mockups, with the GitHub picture from `https://avatars.githubusercontent.com/u/<id>`.

### Phase E — Tests

16. Unit: normalization, `returnTo`, cookie signing and expiry, permanence rules.
17. Integration (Keycloak container, WireMock): sign-in, placeholder claim, refresh, sign-out, CSRF refusal, link, second link, taken account, picture confirmation; every endpoint as anonymous, `student1` and `admin1`.
18. End to end: full sign-in and link in the browser; axe on `/` and `/setup`.

---

## Open Decisions to Resolve Before or During Implementation

| ID | Decision needed | Default if unresolved |
|---|---|---|
| OD-201 | Keycloak claim names and where the role sits | Configurable; `preferred_username`, `name`, `email`, `resource_access.<client>.roles` |
| OD-202 | Token lifetimes | Access token 5 minutes, refresh token 8 hours |
| OD-203 | Landing after sign-in | `returnTo`, else `/setup` while steps are open, else `/projects` |

---

## Complexity Tracking

The custom login controller replaces Spring Security's `oauth2Login`, which needs an HTTP session (DD-2 rules out a session store). It is about 150 lines on top of Spring Security's own OAuth2 client classes and is covered by the login integration tests.
