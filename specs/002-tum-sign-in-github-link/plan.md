# Implementation Plan: TUM Sign-in and GitHub Link (C1)

**Branch**: `002-tum-sign-in-github-link` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

The server runs the Keycloak sign-in itself and keeps no session: the Keycloak access token and refresh token live in `HttpOnly` cookies, and Spring Security validates the access token on every request as a resource server that reads the token from the cookie. Identity owns users and linked accounts. The GitHub link uses the Lanyard GitHub App's user authorization flow, reads `GET /user` once and revokes the token. `GET /api/me` combines Identity's profile with the roles from Access. Platform Services gets its `AuditLog`.

---

## Technical Context

**Language/Version**: Java 25, TypeScript 6.0

**Primary Dependencies**:
- Server: Spring Security 7 (resource server with JWT, OAuth2 client classes for the code exchange, CSRF), Spring `RestClient`, Nimbus JOSE + JWT (comes with Spring Security)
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
│   ├── internal/security/
│   │   ├── SecurityConfig.java              NEW  resource server, cookie token resolver, CSRF, CSP, public paths
│   │   ├── CookieBearerTokenResolver.java   NEW  reads the access-token cookie
│   │   ├── TokenCookies.java                NEW  writes and clears the two cookies
│   │   └── ProblemDetailsHandler.java       NEW  problem+json with a stable code
│   ├── LoginController.java                 NEW  GET /login, GET /login/callback
│   ├── SessionController.java               NEW  POST /api/session/refresh, DELETE /api/session
│   ├── MeController.java                    NEW  GET /api/me, PUT /api/me/picture-confirmation
│   └── GitHubLinkController.java            NEW  POST /api/me/github/link, GET /github/callback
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

server/src/main/resources/db/migration/
├── V001__identity_user_account.sql          NEW
├── V002__identity_linked_account.sql        NEW
└── V003__platform_audit_event.sql           NEW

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

1. Migrations V001 to V003 ([data-model.md](data-model.md)).
2. `UserAccount`, `LinkedAccount`, repositories; `TokenClaims` with normalization (trim, lower case).
3. `AuditLog` and its entity.

### Phase B — Keycloak sign-in and session

4. `SignedStateCookie`: HMAC-SHA256 over the JSON payload with `cookie-signing-key`; 10-minute expiry; `SameSite=Lax`; path `/login` for Keycloak, `/github` for GitHub.
5. `KeycloakSignIn`: authorization URL with `state`, nonce and PKCE (S256); code exchange as a confidential client; ID token check (nonce); refresh; end-session URL.
6. `LoginController`: `GET /login` sets the state cookie and redirects; `GET /login/callback` checks it, exchanges the code, calls `SignInService`, sets the token cookies, redirects to `returnTo`.
7. `SecurityConfig`: resource server with `CookieBearerTokenResolver`, JWT validation (issuer, audience); public paths (`/login/**`, `/github/callback`, later the public lists); CSRF with a cookie token repository readable by the client; content security policy; `401` with `token_expired` when the JWT's `exp` has passed.
8. `SessionController`: refresh and sign-out.

### Phase C — GitHub link and picture

9. `GitHubUserAuthorization`: authorization URL (`allow_signup=false`, `prompt=select_account`, PKCE), code exchange with the client secret, `GET /user`, `DELETE /applications/{client_id}/token`.
10. `GitHubLinkService`: refuse if the user has a link (`409 github_already_linked`); refuse if the GitHub ID is linked to someone else (`github_account_taken`); store; publish `GitHubAccountLinked`; audit `GITHUB_LINKED`.
11. `GitHubLinkController`: `POST /api/me/github/link` returns the URL and sets the state cookie; `GET /github/callback` identifies the user from that cookie (the `Strict` token cookies are not sent on this cross-site redirect), links, and redirects to `/setup?github=<outcome>`.
12. `MeController`: `GET /api/me` (profile from `Authentication` and `UserDirectory`, roles from `PermissionCheck`, open steps), `PUT /api/me/picture-confirmation`.

### Phase D — Client

13. `fetcher.ts`: CSRF header from the `XSRF-TOKEN` cookie; single in-flight refresh; retry once.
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
