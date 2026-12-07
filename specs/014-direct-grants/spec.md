# Feature Specification: Direct Grants and Direct Extensions (REQ-9)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-07

**Status**: Draft

**Input**: REQUIREMENTS.md REQ-9, REQ-2, COC-1, MEM-3; DESIGN.md DD-36, DD-43, DD-44, sections 6.2, 6.4 and 8.7.

---

## Summary

A maintainer or org admin grants developer access without a request to a returning person: someone who has signed in, linked GitHub and held a membership in any project before. The grant names a preset or an end date (cap counted from the day of the grant) and a reason. It waits until the person accepts the code of conduct at their next sign-in; only then is the membership created and the GitHub invitation sent. A grant that is not accepted within `acceptanceTimeout` (30 days) or before its end date lapses, and the grantor is told. A maintainer can also extend an active developer membership directly, without a new acceptance.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Grant (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a maintainer or org admin of the project, **When** they search `GET /api/projects/{id}/grant-candidates?q=`, **Then** they see people who signed in, linked GitHub and held a membership in any project before, without an open grant or a pending or active developer membership in this project.
2. **When** they call `POST /api/projects/{id}/direct-grants` with `userId`, exactly one of `duration` and `endDate`, and a `reason`, **Then** an assigned `NEW` grant is stored as `APPROVED` and waiting for acceptance, the person gets a mail (`REQUEST_DECIDED`) and `DIRECT_GRANT_CREATED` is audited. Nothing goes to GitHub.
3. **Given** a person who is no candidate, **Then** `409 not_a_candidate`; an end date beyond the cap gets `422 end_date_out_of_range`.
4. **Given** a platform admin who is no maintainer or org admin, **Then** `403` (ORG-7).

### User Story 2 — Accept (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a waiting grant, **Then** `GET /api/me` lists the open step `ACCEPT_GRANT` and `GET /api/me/grants` the waiting grants.
2. **When** the person calls `POST /api/grants/{id}/acceptance` with the current conduct hash, **Then** in one transaction the `ConductAcceptance` is stored, a developer membership in `PROVISIONING` is created (fixed end date, or preset counted from joining), `ADD_MEMBER` is queued and `DIRECT_GRANT_ACCEPTED` audited.
3. **Given** a stale hash, **Then** `409 conduct_changed`.

### User Story 3 — Cancel and lapse (Priority: P2)

**Acceptance Scenarios**:

1. **Given** a waiting grant, **When** a maintainer or org admin calls `POST /api/grants/{id}/cancel`, **Then** it becomes `CANCELLED` and is audited.
2. **Given** a waiting grant whose acceptance timeout or end date has passed, **When** the hourly job runs, **Then** it becomes `CANCELLED`, the grantor gets a mail and `DIRECT_GRANT_LAPSED` is audited.
3. **Given** the project's member list, **Then** waiting grants are shown as "Waiting for acceptance" (`GET /api/projects/{id}/direct-grants`).

### User Story 4 — Direct extension (Priority: P2)

**Acceptance Scenarios**:

1. **Given** an active developer membership, **When** a maintainer or org admin calls `POST /api/memberships/{id}/extend` with `endDate` and `reason`, **Then** an assigned `RENEW` grant is stored, the membership's end moves, the person gets a mail and `MEMBERSHIP_EXTENDED` is audited. No GitHub change.
2. **Given** an end date not after the current end or beyond the cap counted from today, **Then** `422 end_date_out_of_range`.

## Requirements *(mandatory)*

- **FR-001**: Candidates MUST be limited as in REQ-9; the grant follows the cap of REQ-2 counted from the day of the grant.
- **FR-002**: Nothing MUST reach GitHub before the acceptance (COC-1).
- **FR-003**: Waiting grants MUST lapse after `acceptanceTimeout` or at their end date, whichever comes first (DD-43).
- **FR-004**: Direct extensions MUST need no new acceptance and change nothing on GitHub.

## Open Decisions

- **OD-1401 — Mail kind of the lapse notice to the grantor.** *Decided 2026-12-07: the default.* Default: `NEW_REQUEST`, the kind maintainers use for work in their projects (DESIGN.md section 13 left it open).
