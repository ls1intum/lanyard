# Feature Specification: Notifications (REQ-6, MEM-4, REQ-10)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-07

**Status**: Draft

**Input**: REQUIREMENTS.md REQ-6, MEM-4, REQ-10; DESIGN.md DD-17, DD-38, DD-39, DD-44, sections 5 and 6.2.

---

## Summary

Lanyard mails the people who need to act or who are affected, through the existing relay (DD-17), and each person chooses which kinds they get; error mails cannot be switched off (REQ-10, DD-39). Mails are written to an outbox in the same transaction as the change and sent by a job, so a relay outage delays mail and loses none.

| Kind | Sent to | When |
|---|---|---|
| `NEW_REQUEST` | Active maintainers of the project; the org admins if it has none | A request or extension request is sent; a direct grant lapsed (to its grantor) |
| `REQUEST_DECIDED` | The person | A request or extension is approved or rejected; a direct grant was made; a membership was revoked or extended directly |
| `ACCESS_ENDING` | The person | A developer membership ends within a reminder offset (default 14 and 3 days) |
| `APPOINTMENT_ENDING` | The maintainer, the org admins of the org and the platform admins | A maintainer appointment ends within a reminder offset |
| `INVITATION_PENDING` | The person | The GitHub invitation is unaccepted for 3 days |
| `NO_MAINTAINER` | The org admins of the org and the platform admins | The last active maintainer of a project ends |
| `EXPIRING_MEMBERS_DIGEST` | Maintainers; org admins for projects without a maintainer | Mondays 08:00 Europe/Berlin, when developer memberships of their projects end within the largest reminder offset |
| `ERROR` | As spec 006 | Unchanged, always sent |

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Maintainers hear about requests (Priority: P1)

1. **Given** a new request or extension request, **Then** each active maintainer of the project who has not switched `NEW_REQUEST` off gets one mail with the project, the requester and a link to the review.
2. **Given** a project with no active maintainer, **Then** its org admins get it.

### User Story 2 — People hear about decisions (Priority: P1)

1. **Given** an approval, rejection (with the comment), direct grant, revocation or direct extension, **Then** the person gets a `REQUEST_DECIDED` mail; it never names who decided (REQ-5).

### User Story 3 — Reminders and digest (Priority: P1)

1. **Given** reminder offsets 14 and 3 days, **When** the daily reminder job runs, **Then** each active membership ending within an offset gets one mail per offset, never twice.
2. **Given** a maintainer appointment, **Then** the maintainer and those who can renew it (org admins, platform admins) are told.
3. **Given** an invitation unaccepted for 3 days, **Then** the person gets one reminder with the invitation link.
4. **Given** Monday 08:00, **Then** each maintainer gets one digest listing the developer memberships of their projects ending within 14 days, if any.

### User Story 4 — Choose mails (Priority: P1)

1. **Given** any signed-in person, **When** they open **Email settings** (`GET`, `PUT /api/me/email-settings`), **Then** they switch each kind on or off; all are on by default; `ERROR` cannot be switched off (`422`).
2. **Given** a kind switched off, **Then** no mail of that kind is queued for the person.

### Edge Cases

- No email address: nothing is queued for that person.
- Relay down: outbox rows stay and are retried every minute with backoff; after 24 hours they are dropped and logged.

## Requirements *(mandatory)*

- **FR-001**: Mails MUST be queued in the transaction of the change and sent by a job (at least once).
- **FR-002**: Preferences MUST be stored per person and kind (DD-39) and applied when the mail is queued.
- **FR-003**: Reminders MUST be sent at most once per membership and offset.
- **FR-004**: No mail MUST name the person who decided a request (REQ-5).
- **FR-005**: Reminder offsets MUST come from `lanyard.access.reminder-offsets` (default `P14D,P3D`); the digest window is the largest offset (DD-44).

## Open Decisions

- **OD-1601 — Default reminder offsets.** *Decided 2026-12-07: the default.* Default: 14 and 3 days (DESIGN.md section 13 left them open).
- **OD-1602 — Digest day.** *Decided 2026-12-07: the default.* Default: Monday 08:00 Europe/Berlin.
- **OD-1603 — Invitation reminder.** *Decided 2026-12-07: the default.* Default: once, after 3 days.
