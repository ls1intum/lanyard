# Quickstart: TUM Sign-in and GitHub Link (C1)

**Feature**: `specs/002-tum-sign-in-github-link`

A validation guide. It assumes [plan.md](plan.md) is implemented and runs against `deploy/compose.test.yaml` (Keycloak test realm, GitHub stubs). Scenario 6 needs the staging GitHub App.

---

## Prerequisites

```bash
docker compose -f deploy/compose.test.yaml up --build
```

WireMock mappings for GitHub's `login/oauth/authorize`, `login/oauth/access_token`, `GET /user` (two users: ID `1001` `octo-student1`, ID `1002` `octo-student2`) and `DELETE /applications/{client_id}/token`.

---

## Scenario 1 — Sign-in and session (US1)

1. Signed out, open `/setup`. **Expect**: redirect to Keycloak.
2. Sign in as `student1`. **Expect**: back on `/setup`; the header shows the name.
3. `GET /api/me`. **Expect**: `tumId` in lower case, `github: null`, `openSteps: [LINK_GITHUB, CONFIRM_PICTURE]`, `roles.platformAdmin: false`.
4. In the browser console, read `document.cookie`. **Expect**: `XSRF-TOKEN` only; no token cookie.
5. Wait until the access token expires (5 minutes in the test realm, or shorten it), then reload. **Expect**: one `401 token_expired`, one `POST /api/session/refresh`, then success.
6. Send `PUT /api/me/picture-confirmation` without the `X-XSRF-TOKEN` header. **Expect**: `403`, code `csrf`.
7. Open `/login?returnTo=https://evil.example`. **Expect**: after sign-in, on `/`.
8. Sign out. **Expect**: both token cookies gone; the Keycloak session ended (opening `/setup` asks for the password again).

## Scenario 2 — Placeholder claim (US1)

1. Insert a placeholder: `INSERT INTO user_account (id, tum_id, created_at, platform_admin_at_last_sign_in) VALUES (gen_random_uuid(), 'student2-tum-id', now(), false)` with `student2`'s TUM ID in upper case.
2. Sign in as `student2`. **Expect**: still one row for that TUM ID, now with name, email and `last_sign_in_at`; an audit event `PLACEHOLDER_CLAIMED`.

## Scenario 3 — GitHub link (US2)

1. As `student1`, click "Link GitHub". **Expect**: redirect to the stubbed authorize URL with `allow_signup=false`, `prompt=select_account`, `code_challenge_method=S256`.
2. Complete with GitHub user `1001`. **Expect**: `/setup?github=linked`; `GET /api/me` shows `github.id = "1001"`, `login = "octo-student1"`; WireMock received the token revocation; an audit event `GITHUB_LINKED`.
3. Call `POST /api/me/github/link` again. **Expect**: `409`, code `github_already_linked`.
4. As `student2`, complete a link that returns GitHub user `1001`. **Expect**: `/setup?github=account_taken`; nothing stored for `student2`.
5. As `student2`, cancel on GitHub (`error=access_denied`). **Expect**: `/setup?github=cancelled`.
6. Call `GET /github/callback` with a valid code but a different `state`. **Expect**: `/setup?github=state_mismatch`; nothing stored.

## Scenario 4 — Picture (US3)

1. As `student2` (not linked), `PUT /api/me/picture-confirmation`. **Expect**: `409 github_not_linked`.
2. As `student1`, open `/setup`. **Expect**: the picture loads from `avatars.githubusercontent.com/u/1001`; the network tab shows no picture request to Lanyard.
3. Confirm. **Expect**: `pictureConfirmedAt` set; `openSteps: []`.

## Scenario 5 — Platform admin (US4)

1. Sign in as `admin1`. **Expect**: `roles.platformAdmin: true`; `platform_admin_at_last_sign_in = true` in the database.
2. Remove the role in the test realm; wait for the access token to expire; reload. **Expect**: `roles.platformAdmin: false`.

## Scenario 6 — Staging App (before go-live)

1. Point the server at the staging App and link a real test GitHub account. **Expect**: GitHub's consent screen asks only to verify the identity (GITHUB_APP.md section 13, item 3); after the link, the App's authorized-apps page shows no remaining token.

## Scenario 7 — Accessibility

1. `pnpm test:e2e`. **Expect**: zero axe violations on `/` and `/setup` (each setup state) in light mode, dark mode and at 390 px.
