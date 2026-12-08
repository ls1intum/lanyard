# Feature Specification: Duration Choice and Extensions

**Feature Branch**: `008-durations-and-extensions`

**Created**: 2026-12-07

**Status**: Draft

**Input**: MVP.md, "Was in dieser Iteration bewusst fehlt", item 2, without the invitation deadline; REQUIREMENTS.md REQ-2, REQ-3, MEM-1, MEM-3, COC-1; DESIGN.md DD-6, DD-37, DD-38, sections 6.4, 7.5, 7.6 and 8.4.

---

## Summary

A student chooses how long access lasts: a preset from the platform configuration (default 1, 4, 6, 9 and 12 months), counted from the day they join the developers team, or a custom end date at most 12 months after the request day. A maintainer can approve with another end date within the same cap. A student with an active developer membership can request an extension. A maintainer approves or rejects it. An extension still open when the membership ends stays open, and approving it creates a new membership. Nobody can approve an end date beyond the cap, not a maintainer and not a platform admin.

Out of scope: Lanyard's own invitation timeout (DD-15; GitHub's 7-day expiry stays as in spec 004, OD-402), direct grants and direct extensions by maintainers (REQ-9, DD-36, phase 2), withdrawing requests (REQ-8), reminders and mails (phase 2), justification text (REQ-7).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Choose a duration when requesting access (Priority: P1)

On the request page the student picks a preset or a custom end date. The page says what the choice means: "4 months from the day you accept the GitHub invitation" or "until 30 June 2027".

**Why this priority**: REQ-2. Most student projects run for a semester, not a year.

**Independent Test**: Request with the 4-month preset, approve, accept the invitation 3 days later, and check that `endsAt` is 4 months after the acceptance.

**Acceptance Scenarios**:

1. **Given** the request page, **Then** it shows the presets from `GET /api/access-periods` and a date field limited to tomorrow … request day + `maxDuration`.
2. **Given** a request with `duration: P4M`, **When** it is approved and the student joins the team on day D, **Then** `endsAt` is D + 4 months (end of that day, Europe/Berlin).
3. **Given** a request with `endDate: 2027-06-30`, **When** it is approved, **Then** `endsAt` is fixed at the end of 30 June 2027, however late the student accepts the invitation.
4. **Given** a request with both `duration` and `endDate`, or neither, **Then** `400`.
5. **Given** a `duration` that is not one of the configured presets, **Then** `422 unknown_duration`.
6. **Given** an `endDate` in the past, today, or after request day + `maxDuration`, **Then** `422 end_date_out_of_range`.

---

### User Story 2 — Approve with another end date (Priority: P1)

A maintainer sees the requested period and may approve it as is, or set an end date instead, within the cap counted from the request day.

**Why this priority**: REQ-3, DD-6. A maintainer must be able to shorten access, for example to the end of the semester.

**Acceptance Scenarios**:

1. **Given** a pending request, **When** the maintainer approves without `endDate`, **Then** the requested period applies.
2. **Given** `endDate` in the approval, **Then** it replaces the requested period and is fixed (scenario 1.3).
3. **Given** an approval `endDate` beyond request day + `maxDuration`, **Then** `422 end_date_out_of_range`, also for a platform admin who is a maintainer.
4. **Given** a custom end date that passed while the request was pending, **When** the maintainer approves without a new `endDate`, **Then** `422 end_date_passed`.

---

### User Story 3 — Request an extension (Priority: P1)

A student with an active developer membership asks for more time: a preset that is added to the current end date, or a new end date after the current one. The student accepts the code of conduct and the guidelines again.

**Why this priority**: MEM-3. Without it, a student who needs another month has to wait until access ends and request again.

**Independent Test**: Extend an active membership ending 2027-03-31 by 1 month, approve it, and check that `endsAt` is 2027-04-30 and no GitHub call was made.

**Acceptance Scenarios**:

1. **Given** an active developer membership, **When** the student sends `POST /api/memberships/{id}/extension-requests` with `duration` or `endDate` and the conduct hashes, **Then** a `RENEW` grant is stored as `PENDING`, with the resulting end date fixed as its `endsAt` and a `ConductAcceptance`.
2. **Given** a preset whose result would lie beyond extension-request day + `maxDuration`, **Then** `422 end_date_out_of_range`. The client offers only the presets that fit.
3. **Given** an `endDate` not after the current `endsAt`, **Then** `422`.
4. **Given** a membership that is not `ACTIVE`, a maintainer membership, or an open grant of the same person in the same project, **Then** `409`.
5. **Given** a stale conduct hash, **Then** `409 conduct_changed`, as for requests.
6. **Given** "Your access", **Then** each active developer membership shows "Request more time", and a pending extension shows its requested end date.

---

### User Story 4 — Decide an extension (Priority: P1)

The extension appears in the project's request list, marked as an extension, with the current and the requested end date. The maintainer approves it, optionally with another end date within the cap, or rejects it with a comment.

**Acceptance Scenarios**:

1. **Given** an extension of an `ACTIVE` membership, **When** it is approved, **Then** in one transaction the grant is `APPROVED`, the membership's `endsAt` moves to the approved date, its `grant_id` points to the new grant, and an audit event `MEMBERSHIP_EXTENDED` is written. No provisioning task is queued.
2. **Given** a rejected extension, **Then** the membership is unchanged and the student sees the comment.
3. **Given** the picture confirmation, **Then** it is required for extensions as for requests (REQ-3).
4. **Given** the maintainer is the requester, **Then** `403 own_request`.

---

### User Story 5 — Late extensions (Priority: P2)

An extension that is still open when its membership ends stays open (DD-37). Approving it creates a new membership, which is provisioned like a new one.

**Acceptance Scenarios**:

1. **Given** an open extension, **When** the membership's end date passes, **Then** the membership ends with `EXPIRED` as usual and the extension stays `PENDING`.
2. **Given** that extension, **When** a maintainer approves it and its end date is still in the future, **Then** a new developer membership is created in `PROVISIONING` with that fixed end date, and `ADD_MEMBER` is queued (and a pending `REMOVE_FROM_ORG` dropped, spec 005).
3. **Given** its end date has passed, **Then** the maintainer must set a new `endDate` within the cap counted from the extension-request day, otherwise `422 end_date_passed`.
4. **Given** the person already has a new pending or active developer membership in the project, **Then** approval answers `409`.

---

### Edge Cases

- **Requests switched off**: a new request is refused, an extension is still allowed (OD-801). A project without any decider (no maintainer, no org admin) refuses extensions with `409 not_open`, because nobody could decide them.
- **Cap and presets disagree**: a preset longer than `maxDuration` fails at server start (configuration check; exists in `Settings`).
- **Preset and months of different length**: `P1M` from 31 January ends on 28 or 29 February (`Period` arithmetic, then end of day).
- **Maintainer appointments** keep their own renewal (`PUT /api/projects/{id}/maintainers/{userId}`, spec 004 and 007). This spec only covers developer memberships.
- **Expiry and approval race**: approval locks the membership row; if expiry ended it first, the late-extension path applies.

---

## Requirements *(mandatory)*

### Functional Requirements

**Configuration**

- **FR-001**: `GET /api/access-periods` MUST return the configured presets, `maxDuration`, and for each preset that it counts from joining the team.

**Requests**

- **FR-002**: `POST /api/projects/{id}/requests` MUST take exactly one of `duration` (one of the presets) or `endDate` (a calendar date). An end date means "until the end of that day in Europe/Berlin" (spec 004).
- **FR-003**: A custom `endDate` MUST lie after the request day and at most `maxDuration` after it.
- **FR-004**: The grant MUST store the `duration` or the fixed `endsAt`. On activation the membership gets the end of the day `startsAt + duration` (Europe/Berlin) for a preset, and keeps the fixed date otherwise (DD-6). This replaces spec 005 SC-004, which counted to the minute.
- **FR-005**: A membership whose fixed end date passes while it is still `PROVISIONING` MUST end with `EXPIRED`, and its pending invitation is cancelled (existing expiry, spec 006).

**Approval**

- **FR-006**: `POST /api/requests/{id}/approve` MUST accept an optional `endDate` that replaces the requested period and lies within the request day + `maxDuration`; otherwise `422`. Nobody can approve beyond the cap (REQ-3).

**Extensions**

- **FR-007**: `POST /api/memberships/{id}/extension-requests` (the owner of the membership) MUST create a `REQUESTED` `RENEW` grant for an `ACTIVE` developer membership, with `duration` or `endDate`, and the conduct hashes. The resulting end date MUST be computed when the extension is requested (current `endsAt` + preset, or the new date), MUST lie after the current `endsAt`, and MUST lie within the extension-request day + `maxDuration`. It is stored as the grant's `endsAt`.
- **FR-008**: At most one open grant per person and project MUST exist, whether request or extension (the existing index `one_pending_request`).
- **FR-009**: The grant MUST reference its membership (`membership_id`).
- **FR-010**: Approving an extension of an `ACTIVE` membership MUST move `endsAt` and write `MEMBERSHIP_EXTENDED` in one transaction, without a provisioning task.
- **FR-011**: Approving an extension of an `ENDED` membership MUST create a new membership as for a new request, with the approved fixed end date (DD-37).
- **FR-012**: `GET /api/projects/{id}/requests` and `GET /api/me/requests` MUST return the grant kind (`NEW`, `RENEW`), the requested period, and for extensions the current end date of the membership.

**Client**

- **FR-013**: The request page MUST show the period picker (mockup `request`) with the presets, a date field and a sentence explaining the result.
- **FR-014**: "Your access" MUST offer "Request more time" on active developer memberships, with the conduct step, and show pending extensions.
- **FR-015**: The review page MUST label extensions and show current and requested end dates; the approval dialog MUST offer an optional end date limited to the cap.

**Audit**

- **FR-016**: `EXTENSION_REQUESTED`, `EXTENSION_APPROVED`, `EXTENSION_REJECTED` and `MEMBERSHIP_EXTENDED` (old and new `endsAt`) MUST be written.

### Key Entities

- **Grant** (`access_grant`) gets `membership_id`. `RENEW` grants always have `endsAt`; `NEW` requested grants have exactly one of `duration` and `endsAt` (DESIGN.md section 7.5).

---

## Success Criteria *(mandatory)*

- **SC-001**: In tests, no approved grant has an end date beyond its request day + `maxDuration`, through any endpoint and any role.
- **SC-002**: With a controlled clock, a preset counts from the day the person joined the team, and a custom date is kept exactly, also when the invitation is accepted 6 days late.
- **SC-003**: Approving an extension of an active membership changes nothing on GitHub.
- **SC-004**: An extension still open at expiry can be approved and leads to a new membership that reaches the team.

---

## Constraints

- **One cap, no exceptions** (DD-6, decided 2026-11-27).
- **Presets are global** (DD-38): no setting per org, no endpoint that changes them.
- **Acceptance with every extension request** (COC-1).

---

## Open Decisions

- **OD-801 — Extensions while requests are switched off.** *Decided 2026-12-07: the default.* Default: allowed. Switching requests off stops new people, not current members. Alternative: blocked like requests.
- **OD-802 — When an extension may be requested.** *Decided 2026-12-07: the default.* Default: at any time while the membership is `ACTIVE`; the cap limits how far. Alternative: only within the reminder window (for example 30 days before the end).
- **OD-803 — Approving a shorter end date for an extension.** *Decided 2026-12-07: the default.* Default: allowed if it is after the current `endsAt`; an approval with an earlier date is `422`, because shortening is revoke (OVW-3), not an extension.

---

## Assumptions

- Specs 001 to 006 are done; spec 007 is not required, but with it org admins also decide extensions.
- `Settings.access().durationPresets()` already reads `duration-presets` from `application.yaml`; the MVP returns no presets from `GET /api/access-periods` only because `AccessService.accessPeriods` returns an empty list.
