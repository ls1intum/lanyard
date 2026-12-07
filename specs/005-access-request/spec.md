# Feature Specification: Access Request and Approval (C3)

**Feature Branch**: `005-access-request`

**Created**: 2026-11-27

**Status**: Draft

**Input**: MVP.md, steps 4 and 5 of "Der Ablauf für Studierende", "Die Entscheidung und der Zugang auf GitHub" and building block C3; REQUIREMENTS.md COC-1 to COC-3, REQ-1 to REQ-4, ACC-4, MEM-1; DESIGN.md DD-6, DD-9 to DD-11, DD-32, sections 6.4, 8.2 and 10.

---

## Summary

The core of Lanyard. A signed-in person with a linked GitHub account and a confirmed picture (spec 002) picks a project that is open for requests (spec 004), reads the AET code of conduct, accepts it and sends a request for developer access. They choose no period: access lasts 12 months from the day they join the developers team on GitHub. A maintainer of the project reviews the request with the person's GitHub picture and either approves it, confirming that the picture fits the person, or rejects it with a comment. On approval Lanyard invites the GitHub account through the GitHub App into the org and the project's developers team (spec 003). When the person accepts GitHub's invitation, the membership becomes active and its end date is set.

Out of scope (MVP.md): a choice of period or end date, extensions, the justification, withdrawing a request, the guidelines (phase 2, ORG-5), all mails except errors (GitHub's own invitation mail tells the person), direct grants, the member overview, a person's memberships in other projects on the review page (OVW-4).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Read and accept the code of conduct (Priority: P1)

Before sending a request, the person sees the current AET code of conduct, fetched from its public page, and confirms it. Lanyard records which version they accepted and when.

**Why this priority**: COC-1 to COC-3. Nobody gets access without having seen and accepted the rules.

**Independent Test**: Configure the stubbed conduct page, open the request page and check that the text and its version are shown; change the page and see an old version refused.

**Acceptance Scenarios**:

1. **Given** the conduct page was fetched, **When** the person opens the request page, **Then** they see the text as the page has it (sanitized) and a link to the page.
2. **Given** the person sends a request, **Then** Lanyard stores the acceptance with the time, the source URL and the hash of the text they saw.
3. **Given** the text changed after the person loaded it, **When** they send the request, **Then** Lanyard refuses with `409`, and the page reloads the new text for them to read and accept.
4. **Given** the page is unreachable but was fetched before, **Then** the stored copy is shown and requests work.
5. **Given** the page was never fetched, **Then** the request page says that requests are not possible right now, and the server answers `503`.
6. **Given** a project in an org outside ls1intum, **Then** the same code of conduct must be accepted (COC-3).

---

### User Story 2 — Request developer access (Priority: P1)

A person picks a project that is open for requests and sends a request. The page says that access lasts 12 months from the day they join the project's team on GitHub.

**Why this priority**: REQ-1, REQ-2. This is the student's whole journey.

**Independent Test**: As `student1` (linked, picture confirmed), request access to "Demo" and find the request in the maintainer's queue.

**Acceptance Scenarios**:

1. **Given** a set-up person and an open project, **When** they send the request, **Then** a pending request exists for the developer role with a duration of 12 months, and the page shows "Waiting for a maintainer".
2. **Given** a person without a GitHub link or without a confirmed picture, **When** they try to request, **Then** the server answers `409` and the page sends them to `/setup`.
3. **Given** a project that is not open for requests, **Then** the request button is not offered, and a direct call answers `409` with the reason.
4. **Given** the person already has a pending request, a pending or active developer membership, or an active maintainer membership in the project, **When** they request again, **Then** the server answers `409`.
5. **Given** the person already has access to another project, **When** they request this one, **Then** it works: a person can be a member of several projects.

---

### User Story 3 — A maintainer reviews and decides (Priority: P1)

A maintainer of the project opens the request queue, sees the person's name, TUM ID, GitHub account and GitHub picture, and decides. Approval needs an explicit confirmation that the picture shows the person. Rejection needs a comment, which the person sees. One maintainer is enough; nobody decides their own request.

**Why this priority**: REQ-3, ACC-4. The maintainer's look at the picture is the identity check of Lanyard.

**Independent Test**: As the maintainer of "Demo", approve one request and reject another with a comment.

**Acceptance Scenarios**:

1. **Given** pending requests, **When** the maintainer opens the queue, **Then** they see them oldest first, each with name, TUM ID, GitHub login (linking to the profile), the GitHub picture, the request date and the period ("12 months from joining the team").
2. **Given** the maintainer has not confirmed the picture, **Then** "Approve" is disabled, and a direct call without `pictureConfirmed: true` answers `422`.
3. **Given** the maintainer confirms and approves, **Then** the request is approved and the person's GitHub account is invited or added to the developers team within a minute.
4. **Given** the maintainer rejects without a comment, **Then** the server answers `422`; with a comment, the request is rejected and the person sees the comment, but not who decided.
5. **Given** two maintainers decide the same request at the same time, **Then** the first decision counts and the second gets `409` with the current state.
6. **Given** a platform admin who is not a maintainer of the project, **When** they try to decide, **Then** the server answers `403`; they may read the queue.
7. **Given** a maintainer who sent a request to their own project (refused by US2, but for example sent before they were appointed), **When** they try to decide it, **Then** the server answers `403`.
8. **Given** the project's org lost its installation since the request was sent, **When** the maintainer approves, **Then** the server answers `409` and the request stays pending.

---

### User Story 4 — Approval gives access on GitHub for 12 months from joining (Priority: P1)

After approval, the person gets GitHub's invitation (or is added at once if they are already in the org). When they accept, they are in the developers team with Write on the project's repositories, and their access ends 12 months after that day.

**Why this priority**: REQ-4 and MEM-1. The whole point of Lanyard.

**Independent Test**: Approve a request for a person outside the org; accept the invitation in the stub; check `startsAt` and `endsAt`.

**Acceptance Scenarios**:

1. **Given** an approved request for a person not in the org, **Then** a developer membership in "provisioning" exists, and Lanyard invites the GitHub account to the org with the developers team.
2. **Given** the person accepts the invitation on day D, **Then** the membership is active, `startsAt` is D, and `endsAt` is 12 months after D (DD-6). Accepting late costs no time.
3. **Given** the person is already in the org (for example through another project), **Then** they are added to the team at once and the membership is active the same minute.
4. **Given** a pending removal from the org for the person (their last membership there just ended), **When** a new request in that org is approved, **Then** the pending removal is cancelled in the same transaction.
5. **Given** the person never accepts and GitHub drops the invitation after 7 days, **Then** the membership ends with `INVITATION_EXPIRED`, and the person can request again (spec 004, OD-402).
6. **Given** the person's GitHub account was deleted, **Then** the membership ends with `PROVISIONING_FAILED` and the reason is shown to the person.

---

### User Story 5 — The person sees where they stand (Priority: P2)

The person sees their requests with their state and, for a rejection, the comment; and their memberships with the end date and, while the invitation is open, a link to accept it on GitHub.

**Why this priority**: REQ-3 requires that the person sees the rejection comment; the rest prevents support questions.

**Independent Test**: As `student1`, open `/access` after a request, after approval and after a rejection.

**Acceptance Scenarios**:

1. **Given** a pending request, **Then** `/access` and `/requests/{id}` show "Waiting for a maintainer" with the date.
2. **Given** an approved request with an open invitation, **Then** the page says "Accept the invitation on GitHub" with a link to the org's invitation page.
3. **Given** an active membership, **Then** the page shows the project, the GitHub team and "Access ends on <date>".
4. **Given** a rejected request, **Then** the page shows the comment and a button to request again.
5. **Given** any of these, **Then** the person never sees who decided.

---

### Edge Cases

- **The person changes their GitHub picture after approval.** Accepted (DESIGN.md section 14): the maintainer saw the old one; the audit log shows who approved.
- **The project's requests are switched off while a request is pending.** The request stays pending and can still be decided (REQ-1).
- **The project's last maintainer is removed while requests are pending.** They wait until a maintainer is appointed (DESIGN.md section 8.5).
- **The conduct text is very large or not HTML.** The fetch has a size limit; Markdown is rendered (OD-503).
- **The developers team was deleted by hand on GitHub.** The addition fails with `TEAM_MISSING`, is reported (spec 006), and the membership stays in "provisioning".
- **The person is offboarded** — not in the MVP (phase 2).
- **The clock passes midnight between loading and sending.** No effect: the end date is set when the person joins the team, not at request time.

---

## Requirements *(mandatory)*

### Functional Requirements

**Code of conduct**

- **FR-001**: Lanyard MUST fetch the page at `conductSourceUrl` over HTTPS only, without credentials, with a timeout (10 s) and a size limit (1 MB), at start and every hour, sanitize it, and keep the latest copy with its SHA-256 hash and fetch time (DD-9). A failed fetch MUST keep the last copy.
- **FR-002**: `GET /api/conduct` MUST return the sanitized text, the source URL, the hash and the fetch time, and `503` with `conduct_unavailable` if no copy exists. The guidelines part MUST be empty in the MVP (ORG-5 is phase 2).
- **FR-003**: Every request MUST carry the hash of the conduct text the person saw; the server MUST refuse a hash that is not the current one (`409`, `conduct_changed`) and store the acceptance (time, source URL, hash) with the grant (DD-10, COC-4). The same text MUST apply in every org (COC-3).

**Request**

- **FR-004**: `POST /api/projects/{id}/requests` MUST accept a request only from a signed-in user with a linked GitHub account (`github_not_linked`) and a confirmed picture (`picture_not_confirmed`), for a project that is open for requests (`project_not_open`, spec 004), and only if the user has no pending request (`request_open`), no pending or active developer membership (`already_member`) and no active maintainer membership (`already_maintainer`, OD-501) in that project. Each refusal MUST be `409` with its code.
- **FR-005**: A request MUST store a grant (`REQUESTED`, `NEW`, `PENDING`) for the developer role with the duration `maxDuration` (12 months) and no end date, together with its conduct acceptance, and write an audit event (REQ-2, DD-6).
- **FR-006**: The request MUST take no period, end date or justification in the MVP. `GET /api/access-periods` MUST return no presets and the maximum, and the client MUST say "12 months from the day you join the team on GitHub".

**Review and decision**

- **FR-007**: `GET /api/projects/{id}/requests` MUST list the requests of the project for its maintainers and, read-only, for platform admins: requester name, TUM ID, GitHub login, GitHub ID, picture address, request time, period, and the conduct acceptance; filterable by status, pending ones oldest first.
- **FR-008**: Only an active maintainer of the project MUST be able to decide; a platform admin who is not a maintainer of the project MUST get `403` (ORG-7); nobody MUST decide their own request (`403`, `own_request`).
- **FR-009**: Approval MUST require `pictureConfirmed: true` (`422` otherwise) and a request that is still pending (`409` with the current state otherwise), and MUST check again that the org's installation is verified and the GitHub resource is ready (`409`, `project_not_ready`).
- **FR-010**: Approval MUST, in one transaction: set the grant `APPROVED` with the decider and time; create a developer membership in `PROVISIONING` linked to the grant; queue `ADD_MEMBER` for the developers team with the person's GitHub ID and login (and one task per other resource of the project, none in the MVP, DD-32); cancel a pending `REMOVE_FROM_ORG` for the person and the org; and write an audit event.
- **FR-011**: Rejection MUST require a comment (1 to 500 characters, `422` otherwise), set the grant `REJECTED` with the comment, the decider and the time, and write an audit event. The person MUST see the comment and MUST NOT see who decided (REQ-3, REQ-5).

**Access on GitHub**

- **FR-012**: The membership MUST become `ACTIVE` when the person is in the developers team, with `startsAt` that time and `endsAt` = `startsAt` + 12 months, through the lifecycle of spec 004 (FR-021 there).
- **FR-013**: A dropped invitation MUST end the membership with `INVITATION_EXPIRED`, a deleted GitHub account with `PROVISIONING_FAILED` (spec 004, FR-022); the person MUST be able to request again.

**The person's view**

- **FR-014**: `GET /api/me/requests` and `GET /api/requests/{id}` MUST show the person's own requests with project, state, dates and the rejection comment, never the decider; another person's request MUST give `404`.
- **FR-015**: `GET /api/me/memberships` MUST show the person's memberships of both roles with project, role, state, `startsAt`, `endsAt`, the end reason, and the GitHub state of the team resource (waiting for the invitation to be accepted, in the team, failed) with the org's invitation link while it is open (DD-32).

**Client**

- **FR-016**: The project list MUST offer "Request access" on open projects to set-up users and show "Requested" or "Member" where that applies.
- **FR-017**: The request page MUST show the conduct text with a link to its source, one confirmation checkbox, the period sentence of FR-006 and "Send request".
- **FR-018**: The request status page and `/access` MUST show the states of US5.
- **FR-019**: The review page MUST show the queue and, per request, the details of FR-007 with the GitHub picture loaded from GitHub, the confirmation checkbox, "Approve" and "Reject" (a dialog with a required comment). The "Manage" menu MUST show maintainers the number of pending requests per project (OD-502).

### Key Entities

- **Grant** *(extended)*: requested grants for the developer role, with `duration` 12 months.
- **ConductAcceptance** *(new)*: one per requested grant: accepted at, source URL, conduct hash; guidelines hash empty in the MVP.
- **Membership** *(extended)*: developer memberships.
- **ConductTextCache** *(new, technical)*: the latest fetched conduct text with its hash and fetch time.

---

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A person with finished setup sends a request in under 2 minutes, reading time not counted.
- **SC-002**: A maintainer decides a request with at most 3 clicks (open, confirm picture, approve) or, for a rejection, 3 clicks and a comment.
- **SC-003**: After approval, the invitation or team addition reaches GitHub within 1 minute.
- **SC-004**: With a controlled clock, a person who joins on 2027-01-15 10:00 has `endsAt` at the end of 2028-01-15 (Europe/Berlin), in every test run. Changed by spec 008 FR-004 on 2026-12-07: a preset ends with the end of its last day, like a custom end date.
- **SC-005**: No request is ever approved without `pictureConfirmed`, by its requester, or by a platform admin who is not a maintainer of the project (integration tests for each).
- **SC-006**: A request with an outdated conduct hash is refused every time.
- **SC-007**: axe reports zero violations on the request, status, access and review pages in light mode, dark mode and at 390 px.

---

## Constraints

- **Identity from the server only**: the GitHub ID used for the invitation comes from the stored link (spec 002), never from the request.
- **No access without accepted rules** (COC-1) and **no access without a maintainer's look at the picture** (REQ-3).
- **One maximum without exceptions**: in the MVP every request gets exactly 12 months from joining; nobody can approve more (DD-6).
- **Privacy**: the review page shows only what the decision needs; the person never learns who decided.

---

## Open Decisions

- **OD-501 — A maintainer requesting developer access in their own project.** A higher role includes the lower ones (DESIGN.md section 7.5), so a maintainer needs no developer membership there. Default: refuse with `409 already_maintainer`.
- **OD-502 — How maintainers learn about new requests without mail.** Mails (REQ-6) come in phase 2. Default: the "Manage" menu and the maintainer's `/access` page show the number of pending requests per project. Maintainers are told at their appointment to check it.
- **OD-503 — The format of the conduct page.** The owner has not yet given the URL (MVP.md, "Offen"). Default: an HTML page is sanitized with an allow-list (headings, paragraphs, lists, links, emphasis); a Markdown file (`text/markdown` or `.md`) is rendered with CommonMark first. The hash is taken over the sanitized HTML.
- **OD-504 — Refresh interval of the conduct page.** Default: at start and every hour; a failed fetch is logged and, from spec 006 on, mailed to the platform admins once a day while it keeps failing.

---

## Assumptions

- Spec 004 is done: projects with ready GitHub resources, active maintainers, the open-for-requests rule and the membership lifecycle.
- The owner provides `conductSourceUrl` before this spec goes live (TIMELINE.md: by 07.12.2026). Until then the test stack serves a sample page.
- GitHub sends the invited person its own invitation mail; Lanyard sends none in the MVP.
