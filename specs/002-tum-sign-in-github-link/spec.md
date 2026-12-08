# Feature Specification: TUM Sign-in and GitHub Link (C1)

**Feature Branch**: `002-tum-sign-in-github-link`

**Created**: 2026-11-27

**Status**: Draft

**Input**: MVP.md, steps 1 to 3 of "Der Ablauf für Studierende" and building block C1; REQUIREMENTS.md ACC-1 to ACC-4 and ORG-7; DESIGN.md DD-2 to DD-4, DD-11, DD-29, sections 6.2, 8.1 and 10; GITHUB_APP.md section 4.

---

## Summary

A person signs in with their TUM account through AET Keycloak. Lanyard binds their user to the Keycloak issuer and subject, reads the `lanyard-admin` role from the token, and then links exactly one GitHub account to the user through the GitHub App's own sign-in. The link is permanent. Last, the person confirms that their GitHub picture shows their face.

This is the mapping from TUM identity to GitHub identity that every later step relies on:

| From | To | Key | Where it comes from |
|---|---|---|---|
| TUM account | `UserAccount` | Keycloak issuer and subject (unique), with a unique TUM ID | The Keycloak access token, read by the server after sign-in |
| `UserAccount` | `LinkedAccount` (GitHub) | numeric GitHub user ID (unique), plus the login | GitHub's `GET /user`, called by the server with a one-time user token that it revokes at once |
| `LinkedAccount` | GitHub org and team membership | numeric GitHub user ID | Specs 003 to 006: every provisioning task carries the ID and the login |

The browser never supplies a TUM ID or a GitHub ID. Both come from a server-to-server exchange with Keycloak and GitHub.

The spec also sets up the session (token cookies, refresh, CSRF, sign-out), `GET /api/me`, the copy of the platform admin role, the permission check service and the audit log.

Out of scope: maintainers and their memberships (spec 004), the code of conduct (spec 005), Slack linking (phase 3), offboarding and deletion of users (phase 2), email settings (phase 2).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Sign in with the TUM account (Priority: P1)

A person opens a page that needs a sign-in, is sent to AET Keycloak, signs in with their TUM account and comes back to the page they wanted. Lanyard recognizes them by their Keycloak issuer and subject from then on.

**Why this priority**: Nothing else in Lanyard works without a known person (ACC-1).

**Independent Test**: Sign in as `student1` of the Keycloak test realm and read `GET /api/me`.

**Acceptance Scenarios**:

1. **Given** no session, **When** the person opens `/setup`, **Then** they are sent to Keycloak, and after signing in they are back on `/setup` with their name shown in the header.
2. **Given** a first sign-in, **When** the callback finishes, **Then** a user with the TUM ID, name and email from the token exists, and `lastSignInAt` is set.
3. **Given** a placeholder user with the same TUM ID (created by a maintainer appointment, spec 004), **When** the person signs in for the first time, **Then** the placeholder becomes their user; no second user is created.
4. **Given** a signed-in person whose access token expired, **When** the client calls the API, **Then** the server answers `401` with the code `token_expired`, the client refreshes the session once and repeats the call, and the person notices nothing.
5. **Given** a signed-in person, **When** they sign out, **Then** both token cookies are cleared and the Keycloak session ends.
6. **Given** a `returnTo` that is not a path of Lanyard (for example `https://evil.example`), **When** the sign-in finishes, **Then** the person lands on `/`.

---

### User Story 2 — Link the GitHub account, once and for good (Priority: P1)

A signed-in person starts the GitHub link, chooses their GitHub account in GitHub's account picker and authorizes the Lanyard App. Lanyard stores the numeric GitHub ID and the login. The link cannot be changed or removed afterwards.

**Why this priority**: The GitHub ID is what Lanyard adds to teams and removes again (ACC-2, ACC-3). It is the core of the TUM-to-GitHub mapping.

**Independent Test**: Link `student1` to a stubbed GitHub user, then try a second link and a link of the same GitHub account by `student2`.

**Acceptance Scenarios**:

1. **Given** a signed-in person without a GitHub link, **When** they start the link, **Then** GitHub shows its account picker and the authorization screen of the Lanyard App, which asks for no permission beyond reading who they are.
2. **Given** the person authorized the App, **When** GitHub sends them back, **Then** Lanyard stores the numeric GitHub user ID and the login, revokes the GitHub token at once, and the setup page shows "GitHub account @login linked".
3. **Given** a person with a GitHub link, **When** they try to start another link, **Then** Lanyard refuses with `409` and explains that the link is permanent.
4. **Given** a GitHub account that is already linked to another TUM account, **When** someone else completes a link with it, **Then** Lanyard refuses, stores nothing and shows that this GitHub account belongs to another TUM account.
5. **Given** the person cancels on GitHub, **When** GitHub sends them back, **Then** the setup page says that nothing was linked, and they can start again.
6. **Given** any request to the server, **When** it carries a GitHub ID or login in the body, the query or a header, **Then** the server ignores it for linking; only the value from GitHub's `GET /user` counts.

---

### User Story 3 — Confirm the GitHub picture (Priority: P1)

The setup page shows the person's GitHub picture, loaded by the browser straight from GitHub. The person confirms that it shows their face. Maintainers rely on this picture when they decide (spec 005).

**Why this priority**: ACC-4. A request needs a confirmed picture (REQ-1).

**Independent Test**: Confirm the picture for a linked user and read `pictureConfirmedAt` from `GET /api/me`.

**Acceptance Scenarios**:

1. **Given** a linked GitHub account, **When** the setup page loads, **Then** it shows the picture from `avatars.githubusercontent.com` for the stored GitHub ID; Lanyard does not store or proxy the picture.
2. **Given** the person confirms, **Then** `pictureConfirmedAt` is set, and the setup step shows as done.
3. **Given** no GitHub link, **When** the client tries to confirm, **Then** the server answers `409` with the code `github_not_linked`.

---

### User Story 4 — Platform admins are recognized from Keycloak (Priority: P2)

A person whose token carries the role `lanyard-admin` is a platform admin for exactly as long as the token carries it. Lanyard stores no platform admins; it keeps a copy of whether the last sign-in carried the role, only to list them and to mail them errors (spec 006).

**Why this priority**: ORG-7. Specs 004 and 006 need it; this spec only needs to read it correctly.

**Independent Test**: Sign in as `admin1` and as `student1` and compare the roles in `GET /api/me`.

**Acceptance Scenarios**:

1. **Given** `admin1` signs in, **When** the client reads `GET /api/me`, **Then** `roles.platformAdmin` is `true`, and the user's role copy is `true` with the sign-in time.
2. **Given** the role is removed in Keycloak, **When** the current access token expires and is refreshed, **Then** `roles.platformAdmin` is `false`; the copy changes at the next sign-in.
3. **Given** a platform admin, **When** they call any endpoint that decides on access, **Then** the role alone does not let them pass (checked again in specs 004 and 005).

---

### User Story 5 — The setup checklist guides the person (Priority: P2)

After the sign-in, the person sees what is still missing before they can request access: link GitHub, confirm the picture.

**Why this priority**: Without it, people find out at request time (spec 005) what they should have done before.

**Independent Test**: Sign in as a new user and follow the checklist to the end.

**Acceptance Scenarios**:

1. **Given** a new user, **When** they open `/setup`, **Then** they see two steps, "Link GitHub" and "Confirm your picture", the second one disabled until the first is done.
2. **Given** both steps are done, **Then** `GET /api/me` lists no open steps, and the page links to the project list.

---

### Edge Cases

- **The token has no TUM ID claim.** The sign-in is refused with a message that the account cannot be used for Lanyard; nothing is stored, and the reason is logged without personal data.
- **TUM IDs in another letter case.** TUM IDs are trimmed and stored in lower case, so a placeholder `GE98DEF` and a sign-in as `ge98def` are the same user.
- **Name or email changed in Keycloak.** Updated at the next sign-in. Missing name or email claims leave the stored values as they are.
- **The state cookie is missing, expired or does not match.** The callback (Keycloak or GitHub) stores nothing and shows an error page with a link to start again.
- **Two tabs link GitHub at the same time.** The database's unique constraints let one win; the other gets `409`.
- **The person revokes the Lanyard App on GitHub later.** Nothing changes: Lanyard holds no GitHub token, and the link stays (ACC-3).
- **The GitHub login is renamed later.** The numeric ID stays the key; the stored login is refreshed when GitHub reports it (spec 003).
- **The refresh token has expired too.** The client sends the person to `/login?returnTo=<current path>`.
- **GitHub is down during the link.** The link fails with a message to try again later; nothing is stored.

---

## Requirements *(mandatory)*

### Functional Requirements

**Sign-in and session**

- **FR-001**: The only sign-in MUST be AET Keycloak with the OIDC authorization code flow, with PKCE and `state`, the server acting as a confidential client.
- **FR-002**: The server MUST keep `state`, the PKCE verifier, the nonce and `returnTo` in a short-lived signed cookie with `SameSite=Lax` (DESIGN.md section 8.1), and accept the callback only when they match.
- **FR-003**: After the code exchange, the server MUST validate the tokens and read the TUM ID, name, email and roles from the configured claims (OD-201).
- **FR-004**: The server MUST bind the user to the validated issuer and subject at first sign-in, claiming a matching never-signed-in placeholder by TUM ID (trimmed, lower case) if present. Later sign-ins MUST match the bound identity and TUM ID. The server MUST update name, email, `lastSignInAt` and the role copy.
- **FR-005**: The server MUST set access and refresh tokens in `__Host-` cookies with `HttpOnly`, `Secure`, `Path=/` and `SameSite=Strict`. Session handlers are the only consumers of the refresh cookie.
- **FR-006**: Protected `/api` requests MUST validate the access token (signature, issuer, audience, expiry) and its account binding. Public catalog reads and the refresh and sign-out handlers have their own session rules. An expired token MUST give `401` with the code `token_expired`; a missing token `401` with `not_signed_in`.
- **FR-007**: `POST /api/session/refresh` MUST renew both cookies with the refresh token, or answer `401` with `session_expired` and clear the cookies when Keycloak rejects the token. When Keycloak cannot be reached or fails, it MUST answer `503` with `keycloak_unavailable` and keep the cookies. The GitHub link callback MUST refresh an access token that expired while the person was on GitHub.
- **FR-008**: Every state-changing API call MUST carry the CSRF token from the `__Host-lanyard_csrf` cookie in the `X-CSRF-TOKEN` header, checked by Spring Security's CSRF protection. Sign-in and refresh MUST issue a new token. Missing or mismatched values MUST return `403` with `csrf`, and a rejected call without a cookie MUST issue one.
- **FR-009**: `DELETE /api/session` MUST revoke the Keycloak session using the refresh token and clear the access, refresh and CSRF cookies. It MUST return the local home URL on successful revocation or the Keycloak logout URL if revocation could not complete.
- **FR-010**: `returnTo` MUST be a path of Lanyard itself; anything else MUST be replaced by `/`.

**TUM-to-GitHub mapping**

- **FR-011**: The TUM ID MUST be unique across users and MUST support administrator lookup before a GitHub account is linked. A TUM ID alone MUST NOT authenticate an existing account.
- **FR-012**: The GitHub link MUST use the user authorization flow of the Lanyard GitHub App (no OAuth App), with `state` bound to the signed-in user in a signed `SameSite=Lax` cookie, PKCE (S256), `allow_signup=false` and `prompt=select_account` (GITHUB_APP.md section 4).
- **FR-013**: The server MUST read the numeric GitHub user ID and the login with `GET /user`, using the user token from the code exchange, then revoke that token with `DELETE /applications/{client_id}/token` and keep it nowhere.
- **FR-014**: A user MUST have at most one GitHub account, and a GitHub account MUST belong to at most one user. Once stored, the link MUST NOT be changed or removed by any endpoint (ACC-3).
- **FR-015**: The GitHub ID and login MUST never be taken from the client.
- **FR-016**: Storing the link MUST publish "GitHub account linked" (`IdentityEvents`) and write an audit event in the same transaction.

**Picture**

- **FR-017**: `PUT /api/me/picture-confirmation` MUST set `pictureConfirmedAt` for a linked user and answer `409` (`github_not_linked`) otherwise. Lanyard MUST NOT store or serve pictures; the content security policy MUST allow images only from Lanyard and `avatars.githubusercontent.com` (DD-11).

**Roles and permissions**

- **FR-018**: A person MUST be a platform admin exactly while their access token carries the role `lanyard-admin`. The server MUST store a copy of whether the last sign-in carried it, with its time, and use the copy only to list and mail platform admins (DD-29).
- **FR-019**: Every permission decision MUST go through `PermissionService` in `access` behind the `PermissionCheck` interface; controllers MUST NOT check roles themselves (ArchUnit rule 4).
- **FR-020**: `GET /api/me` MUST return the profile, the linked GitHub account, the roles (platform admin from the token; maintainer memberships and org admin orgs, empty until spec 004 and after the MVP) and the open setup steps.

**Audit**

- **FR-021**: `AuditLog` MUST store append-only events with time, actor type and actor, affected user, action, org, project, subject, old and new values and details (DD-41). This spec writes `GITHUB_LINKED` and `PLACEHOLDER_CLAIMED`.

**Client**

- **FR-022**: The client MUST show "Sign in" in the header when signed out and the person's name with "Sign out" when signed in; pages that need a sign-in MUST send the browser to `/login?returnTo=<path>`.
- **FR-023**: `fetcher.ts` MUST add the CSRF header to every state-changing call and, after a `401` with `token_expired`, call `POST /api/session/refresh` once (one refresh at a time per tab) and repeat the call.
- **FR-024**: `/setup` MUST show the two steps of US5, the GitHub picture, and the outcome of the link (linked, cancelled, account taken, error).

### Key Entities

- **UserAccount** *(new)*: A person bound to an OIDC issuer and subject, with a unique TUM ID. Name and email from the token, `pictureConfirmedAt`, `lastSignInAt`, `offboardedAt` (used from phase 2), and the copy of the platform admin role. A placeholder has only the TUM ID.
- **LinkedAccount** *(new)*: One account per provider and user; for GitHub the numeric user ID (`externalId`), the login (`username`) and `linkedAt`. Never changed.
- **AuditEvent** *(new)*: Append-only record of what happened, who did it and to whom.

---

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A new person gets from the landing page to a linked GitHub account and a confirmed picture in under 2 minutes.
- **SC-002**: No endpoint accepts a TUM ID or GitHub ID from the client for the person's own identity (checked in the contract and by a test that sends one).
- **SC-003**: Linking a GitHub account that is already linked to another user fails in every attempt, also when two attempts run at the same time.
- **SC-004**: Integration tests call every endpoint of this spec signed out, as `student1` and as `admin1`, and get the documented answer each time.
- **SC-005**: Page scripts cannot read the token cookies (checked in the end-to-end test with `document.cookie`).
- **SC-006**: axe reports zero violations on `/` and `/setup` in light mode, dark mode and at 390 px width.

---

## Constraints

- **Permanent link** (ACC-3): the person cannot change or remove their GitHub link. Since spec 018 a platform admin can remove a wrongly linked account once the person has no open access.
- **No GitHub token is kept** (DD-4): the user token exists only for the duration of the callback.
- **Privacy**: TUM IDs and GitHub accounts are personal data. Logs hold user IDs (UUIDs), never TUM IDs, names, emails or GitHub logins.
- **Least privilege**: the GitHub App asks for no account permissions (GITHUB_APP.md GA-4).
- **Testability**: every flow runs against the Keycloak test realm and the GitHub stubs of spec 001.

---

## Open Decisions

- **OD-201 — Keycloak claims.** Which claims hold the TUM ID, name and email, and whether `lanyard-admin` is a realm role or a client role (REQUIREMENTS.md section 9; ITG_ABSTIMMUNG.md question 2). Default until the ITG answers: claim names are configuration (`lanyard.keycloak.claims.*`) with the defaults `preferred_username` (TUM ID), `name`, `email` and `resource_access.<client-id>.roles` (roles). The test realm maps its users to these names.
- **OD-202 — Access token lifetime.** Set in Keycloak by the ITG; DESIGN.md section 10 asks for a few minutes. Default: 5 minutes, refresh token 8 hours.
- **OD-203 — Where the person lands after sign-in.** Default: `returnTo` if given; otherwise `/setup` while setup steps are open, else `/projects` (spec 004).

---

## Assumptions

- The ITG has registered a confidential Keycloak client for Lanyard with an audience mapper, for the test and production realms (TIMELINE.md, dependencies).
- The staging GitHub App is registered with the callback URL `https://<host>/github/callback` and its client secret is a secret file (GITHUB_APP.md section 2). The production App follows before go-live.
- `PermissionService` lives in `access` from this spec on, although its maintainer checks arrive with spec 004 (PROJECT_LAYOUT.md section 2).
