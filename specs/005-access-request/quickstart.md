# Quickstart: Access Request and Approval (C3)

**Feature**: `specs/005-access-request`

A validation guide on `deploy/compose.test.yaml`. Scenario 7 repeats the main path on the staging App with real test accounts; it is the "request flow complete on staging" checkpoint of TIMELINE.md (18.12.2026).

---

## Prerequisites

Specs 001 to 004 done. Project "Demo" in `sandbox-org` is ready and open, with `maintainer1` as active maintainer. `student1` is linked (GitHub 1001, not in the org) with a confirmed picture; `student2` is signed in but not linked. WireMock serves the conduct page at `https://conduct.test/code-of-conduct` (configured as `conductSourceUrl`).

---

## Scenario 1 — Code of conduct (US1)

1. `GET /api/conduct`. **Expect**: sanitized HTML (no `<script>` even though the stub page has one), the source URL, a 64-character hash, `guidelines: null`.
2. Stop the conduct stub and restart the server. **Expect**: `GET /api/conduct` still answers from the stored copy.
3. Empty `conduct_text_cache`, keep the stub stopped, restart. **Expect**: `503 conduct_unavailable`; the request page says requests are not possible right now.

## Scenario 2 — Request (US2)

1. As `student2`, `POST /api/projects/{demo}/requests`. **Expect**: `409 github_not_linked`.
2. As `student1`, open "Demo" → "Request access". **Expect**: the conduct text, one checkbox, "12 months from the day you join the team on GitHub", no period picker, no justification field.
3. Change the stub page, then send with the old hash. **Expect**: `409 conduct_changed`; the page reloads the text.
4. Send with the current hash. **Expect**: `201`; `/requests/{id}` shows "Waiting for a maintainer"; a grant `PENDING` with `duration = P12M`; a `conduct_acceptance` row; audit `REQUEST_SENT`.
5. Send again. **Expect**: `409 request_open`.
6. As `maintainer1`, request access to "Demo". **Expect**: `409 already_maintainer`.

## Scenario 3 — Review (US3)

1. As `maintainer1`, open "Manage". **Expect**: "Demo" with 1 pending request.
2. Open the queue. **Expect**: `student1` with TUM ID, `@octo-student1`, the picture from `avatars.githubusercontent.com/u/1001`, the request date, "12 months from joining the team"; "Approve" disabled.
3. Call `POST /api/requests/{id}/approve` with `pictureConfirmed: false`. **Expect**: `422 picture_not_confirmed`.
4. As `admin1` (not a maintainer of "Demo"), approve. **Expect**: `403`.
5. As `maintainer1`, confirm the picture and approve. **Expect**: grant `APPROVED`; developer membership `PROVISIONING`; one `ADD_MEMBER` task for `demo-developers` with `githubId 1001`; audit `REQUEST_APPROVED`.
6. Approve the same request again. **Expect**: `409 not_pending`.
7. Let `student2` (now linked and confirmed) send a request; reject it without a comment. **Expect**: `422 comment_required`. Reject with "Please use a picture that shows your face." **Expect**: `student2` sees the comment on `/requests/{id}`, not who decided.

## Scenario 4 — Access on GitHub (US4)

1. After scenario 3.5, **Expect**: the stub received `POST /orgs/sandbox-org/invitations` with `invitee_id: 1001` and the developers team ID; `/access` shows "Accept the invitation on GitHub" with the link.
2. Set the clock to 2027-01-15 10:00 Europe/Berlin, switch the stub's team membership to `active` and send `member_added`. **Expect**: membership `ACTIVE`, `starts_at` 2027-01-15 10:00, `ends_at` 2028-01-15 10:00 (Europe/Berlin).
3. Approve a request of a person who is already an active org member. **Expect**: added to the team directly; `ACTIVE` within a minute.
4. Appoint `student2` as maintainer of "Demo 2" (same org), let it become active, then let the stub answer `502` for org removals and remove the appointment. **Expect**: a pending `REMOVE_FROM_ORG` for `student2`. Now approve `student2`'s request in "Demo". **Expect**: the pending `REMOVE_FROM_ORG` is cancelled in the same transaction, and `student2` stays in the org.
5. Put an open invitation into the stub's failed invitations and wait for the watcher. **Expect**: membership `ENDED`, `INVITATION_EXPIRED`; the person can request again.

## Scenario 5 — The person's view (US5)

1. As `student1`, open `/access`. **Expect**: "Demo", developer, "Access ends on 15 January 2028", the team `demo-developers`; no decider shown anywhere.

## Scenario 6 — Accessibility

1. `pnpm test:e2e`. **Expect**: zero axe violations on the request, status, access and review pages in light mode, dark mode and at 390 px.

## Scenario 7 — Staging

1. With the staging App, the sandbox org and two real test accounts (one as maintainer, one as student), run scenarios 2 to 4 by hand. **Expect**: GitHub's invitation mail arrives; after accepting, the student is in `demo-developers` with Write on the repositories, and `/access` shows the end date 12 months after that day.
