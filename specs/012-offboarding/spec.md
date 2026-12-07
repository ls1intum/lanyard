# Feature Specification: Offboarding (ACC-7)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-07

**Status**: Draft

**Input**: REQUIREMENTS.md ACC-7, REQ-3; DESIGN.md DD-40, sections 6.2 and 8.6; GITHUB_APP.md GA-12, GA-14.

---

## Summary

A platform admin offboards a person: in one transaction every pending and active membership of the person ends with the reason `OFFBOARDED`, every open grant (requests, extensions, waiting direct grants) is cancelled, and the removal from every team and every org is queued, whatever the org's cleanup mode. The user and the GitHub link stay. Offboarding is not a ban: the person counts as offboarded until they sign in again and may then request access again; maintainers see the offboarding date on such requests.

Out of scope: deleting a user (ACC-8), deletion requests by the user.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Find a person (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a platform admin, **When** they search `GET /api/users?q=` by TUM ID, name or GitHub login, **Then** they see matching users with their GitHub login, last sign-in, offboarding date and number of open memberships.
2. **Given** anyone else, **Then** `403`.

### User Story 2 — Offboard (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a platform admin, **When** they call `POST /api/users/{id}/offboard` with `preview: true`, **Then** they see the memberships that would end and the grants that would be cancelled; nothing changes.
2. **When** they confirm, **Then** in one transaction: `offboardedAt` is set, every open membership ends with `OFFBOARDED`, open grants become `CANCELLED`, team removals and `REMOVE_FROM_ORG` are queued for every org of the person regardless of the cleanup mode, and `USER_OFFBOARDED` is audited with the counts.
3. **Given** the platform admin themselves, **Then** `409 own_offboarding`.
4. **Given** an org owner, **Then** the org removal is skipped by the owner guard and the platform admins are told (GA-12).

### User Story 3 — Coming back (Priority: P2)

**Acceptance Scenarios**:

1. **Given** an offboarded person, **When** they sign in again, **Then** they are no longer offboarded (`offboardedAt` earlier than `lastSignInAt`) and can request access.
2. **Given** such a request, **Then** the review shows "Offboarded on <date>" (`requester.offboardedAt`).

## Requirements *(mandatory)*

- **FR-001**: Offboarding MUST end all memberships of both roles, cancel all open grants and queue all removals in one transaction, and audit it.
- **FR-002**: The user record and the GitHub link MUST stay (ACC-3).
- **FR-003**: Platform admins MUST NOT offboard themselves.
- **FR-004**: The review of a request MUST show the date of the requester's last offboarding.

## Success Criteria

- **SC-001**: After offboarding, the person has no pending or active membership and no open grant, and every team and org removal is queued, also in `MANUAL` orgs.

## Open Decisions

- **OD-1201 — Mail to the offboarded person.** *Decided 2026-12-07: the default.* Default: none; the platform admin tells the person.
