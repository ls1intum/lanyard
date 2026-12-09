# Research: TUM Sign-in and GitHub Link (C1)

**Feature**: `specs/002-tum-sign-in-github-link`
**Date**: 2026-11-27

---

## R1 — Server-side sign-in without a session

**Decision**: The server builds the Keycloak authorization request itself and exchanges the code with Spring Security's OAuth2 client classes (token response client, ID token decoder). State, verifier, nonce and `returnTo` travel in a signed cookie, not in an HTTP session. After the exchange the server sets the access token and refresh token as cookies, and every later request is authenticated by Spring Security's resource server reading the JWT from the cookie.

**Rationale**: DD-2: no session store, tokens out of reach of scripts, the platform admin role read from the token on every request. `oauth2Login()` keeps the authorization request and the authenticated user in an HTTP session, which would need a session store or sticky state.

**Alternatives considered**: `oauth2Login()` with Spring Session JDBC (a session table and a second source of truth for the role); a public client in the browser (tokens readable by scripts, ruled out by DD-2).

---

## R2 — Cookies and their `SameSite` values

**Decision**:

| Cookie | Content | `SameSite` | Path | Lifetime |
|---|---|---|---|---|
| `lanyard_at` | Keycloak access token | `Strict` | `/` | token lifetime |
| `lanyard_rt` | Keycloak refresh token | `Strict` | `/api/session` | refresh token lifetime |
| `lanyard_login` | signed state for Keycloak | `Lax` | `/login` | 10 minutes |
| `lanyard_gh_link` | signed state for GitHub, with the user ID | `Lax` | `/github` | 10 minutes |
| `__Host-lanyard_csrf` | CSRF token, readable by the client | `Strict` | `/` | 8 hours, renewed at sign-in and refresh |

All are `Secure`; all but `__Host-lanyard_csrf` are `HttpOnly`.

**Rationale**: DESIGN.md sections 8.1 and 10. Both callbacks arrive as cross-site redirects, so `Strict` cookies are not sent there; the `Lax` state cookies are. The GitHub callback therefore identifies the user from `lanyard_gh_link`, which the server signed when the signed-in user started the link. When the GitHub callback arrives without the access cookie, the server answers with the web client's `index.html` instead of linking. Its `github/callback` route shows the loading state and reloads the callback with `resume=true`; that navigation starts from a Lanyard page, so the `Strict` cookies are sent. A `3xx` redirect cannot do this, because browsers treat every request in a redirect chain that began on another site as cross-site. The route sits outside the app shell and makes no API calls: without the access cookie, `/api/me` and the refresh that follows would fail and clear the session cookies in the middle of linking. Without the web client's build (local development), the server sends a plain page that does the same.

---

## R3 — CSRF

**Decision**: Spring Security's cookie CSRF token repository (`__Host-lanyard_csrf` cookie, `X-CSRF-TOKEN` header) with the unmasked request handler, because the web client reads the token from the cookie. Sign-in and refresh issue a new token. `fetcher.ts` adds the header to `POST`, `PUT`, `PATCH` and `DELETE`.

**Rationale**: `SameSite=Strict` already blocks most cross-site requests; the token covers the rest (DESIGN.md section 10). The webhook endpoint (spec 003) is exempt, because it has its own signature check and no cookie. A token signed for the access token was used before and dropped for Spring's standard protection: `__Host-`, `Secure` and `SameSite=Strict` already stop the cookie injection that the binding guarded against (issue #40).

---

## R4 — The TUM ID as the key

**Decision**: The TUM ID from the configured claim, trimmed and in lower case, is the unique key of `UserAccount`. A placeholder (spec 004) is a `UserAccount` with only the TUM ID and no `lastSignInAt`; the first sign-in with that TUM ID fills in the rest.

**Rationale**: DD-3: maintainers are appointed by TUM ID before they ever sign in. Lower case avoids two users for one person when an admin types the ID in upper case.

**Alternatives considered**: the Keycloak subject (`sub`) as the key. It is stable, but admins do not know it and cannot appoint by it. The `sub` can be added as a second column later if the ITG recommends it.

---

## R5 — Linking with the GitHub App, not an OAuth App

**Decision**: The user authorization flow of the same GitHub App (GA-1, DD-4). The server reads `GET /user` once, stores `id` (as text, the diagram's `externalId : String`) and `login`, and revokes the token with `DELETE /applications/{client_id}/token`.

**Rationale**: One registration and one secret to protect. The App has no account permissions, so the user token can do nothing but identify the person. Revoking it at once means a leaked database holds no GitHub tokens.

**To verify on the staging App**: GITHUB_APP.md section 13, item 3 (`GET /user` works without account permissions and the consent screen shows only the identity request). Spec 003 runs all section 13 checks; this one is needed here first.

---

## R6 — The numeric GitHub ID is the key downstream

**Decision**: Everything that talks to GitHub later uses the numeric ID; the login is for display and for the GitHub calls that need it, and is refreshed from the ID.

**Rationale**: GitHub logins can be renamed; IDs cannot (GITHUB_APP.md section 12). Invitations take `invitee_id` (the ID); team membership calls take the login.

---

## R7 — Pictures without storage

**Decision**: The client shows `https://avatars.githubusercontent.com/u/<githubId>`; the content security policy allows `img-src 'self' https://avatars.githubusercontent.com`.

**Rationale**: DD-11 and ACC-4: Lanyard stores no pictures; the browser loads them from GitHub.

---

## R8 — `GET /api/me` across modules

**Decision**: `MeController` in `webapi` calls `Authentication` and `UserDirectory` (identity) for the profile and `PermissionCheck` (access) for the roles. Identity never calls access.

**Rationale**: Keeps the dependency graph of DESIGN.md section 5 acyclic.
