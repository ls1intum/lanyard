# Feature Specification: Member Overview

**Feature Branch**: `009-member-overview`

**Created**: 2026-12-07

**Status**: Draft

**Input**: MVP.md, "Was in dieser Iteration bewusst fehlt", item 4; REQUIREMENTS.md OVW-1, OVW-2; DESIGN.md sections 6.4 (`GET /api/projects/{id}/memberships`, `GET /api/organizations/{id}/memberships`) and 16 (`members` mockup).

---

## Summary

Maintainers see every member of their projects. Org admins see the members of every project in their org. Platform admins see everyone. Each row shows the person's TUM identity, GitHub account, project, role, state and end date. The list can be searched and filtered by TUM ID, GitHub login, name, project, role, state and end date. It is read-only: revoking access early (OVW-3) and direct grants and extensions (REQ-9) come in phase 2.

Out of scope: revoke (OVW-3), cross-project view on requests (OVW-4), audit log views (OVW-5), export.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — A maintainer sees the members of their project (Priority: P1)

On a project's "Members" tab, a maintainer sees the developers and the maintainers of that project, with their state and end date.

**Why this priority**: OVW-1. Maintainers need to know who has access and until when.

**Independent Test**: As `maintainer1`, open "Demo" → Members and compare it with the memberships in the database.

**Acceptance Scenarios**:

1. **Given** a maintainer of "Demo", **When** they open Members, **Then** they see every `PROVISIONING` and `ACTIVE` membership of both roles, each with name, TUM ID, GitHub login and picture, role, state ("Invitation sent", "Active"), start date, end date, and whether an extension is open.
2. **Given** the filter "Ended", **Then** ended memberships are listed with their end reason, as long as they are kept (DESIGN.md NFR Privacy).
3. **Given** a maintainer of "Demo" who is not a maintainer of "Other", **When** they call `GET /api/projects/{other}/memberships`, **Then** `403`.
4. **Given** a developer, **Then** `403`; they see only their own memberships ("Your access").

---

### User Story 2 — An org admin sees all members of their org (Priority: P1)

**Why this priority**: OVW-1: "org admins see all projects of their org."

**Acceptance Scenarios**:

1. **Given** an org admin of `sandbox-org` (spec 007), **When** they open the org's members page, **Then** they see the memberships of every project in the org, with a project column and filter.
2. **Given** a person with memberships in two projects of the org, **Then** they appear once per membership.

---

### User Story 3 — A platform admin sees everything (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a platform admin, **Then** they can open the members page of any org and of any project.
2. **Given** a platform admin, **When** they open "All members", **Then** they see the memberships across all orgs, with an org filter.
3. **Given** a platform admin who is not a maintainer, **Then** the page offers no actions on memberships (ORG-7).

---

### User Story 4 — Search and filter (Priority: P2)

**Why this priority**: OVW-2. A project with 80 students needs a search.

**Acceptance Scenarios**:

1. **Given** `q=ga12`, **Then** rows whose TUM ID, GitHub login or name contain it (case-insensitive) are shown.
2. **Given** `endsBefore=2027-03-31`, **Then** only memberships ending on or before that day are shown, sorted by end date.
3. **Given** `role`, `status` and `project` filters, **Then** they combine with AND.
4. **Given** more than 50 rows, **Then** the list is paginated, and the filters are kept in the page address so that a link can be shared.

---

### Edge Cases

- **Maintainer appointed but GitHub not linked**: listed with "GitHub not linked" and no login.
- **Placeholder user** (appointed by TUM ID, never signed in): listed with TUM ID only.
- **Org admins**: listed in a separate block "Org admins" above the table, from the owner list (spec 007). They have no membership for that role (MEM-1).
- **Membership with a failed resource**: the state shows "Problem" with the failure kind, so that maintainers see what the error mail reported.
- **Large org**: the org query uses the `membership_organization_user` index; a page is at most 100 rows.

---

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: `GET /api/projects/{id}/memberships` MUST return the memberships of the project to its maintainers, the org admins of its org and platform admins; others get `403`.
- **FR-002**: `GET /api/organizations/{id}/memberships` MUST return the memberships of all projects of the org to its org admins and platform admins.
- **FR-003**: `GET /api/memberships` MUST return the memberships of all orgs to platform admins.
- **FR-004**: Each row MUST carry: membership ID, user ID, name, TUM ID, GitHub ID and login (if linked), org, project, role, status, the resource state (`INVITATION_SENT`, `IN_TEAM`, `PROBLEM`), `startsAt`, `endsAt`, `endedAt`, `endReason`, and whether a `RENEW` grant is pending.
- **FR-005**: All three endpoints MUST accept `q`, `role`, `status` (default `PROVISIONING` and `ACTIVE`), `project` (not on the project endpoint), `organization` (only on `/api/memberships`), `endsBefore`, `sort` (`endsAt`, `name`, `project`; default `endsAt`), `page` and `size` (at most 100).
- **FR-006**: Ended memberships MUST be listed only within the retention of request details (NFR Privacy, DD-28). *Until the retention job of DD-28 exists, ended memberships are listed without a time limit when the `ENDED` status filter is chosen (decided 2026-12-07).*
- **FR-007**: The user data MUST come from `UserDirectory` in one batch per page; Access Management MUST NOT read Identity's tables.
- **FR-008**: The web client MUST show a "Members" tab on the project page (mockup `members`), a members page per org for org admins and platform admins, and "All members" for platform admins, with search, filters and pagination in the page address.
- **FR-009**: The existing `GET /api/projects/{id}/members` for external tools stays unchanged.

### Key Entities

No new entities. Read model over `membership`, `access_grant`, `provisioning_task` (resource state) and `UserDirectory`.

---

## Success Criteria *(mandatory)*

- **SC-001**: In tests, every role sees exactly the rows OVW-1 allows, and nothing else, through all three endpoints.
- **SC-002**: A page of 100 rows in an org with 2,000 memberships loads in under 500 ms on the test stack.
- **SC-003**: Every screen passes the axe check in light and dark mode and on a phone.

---

## Open Decisions

- **OD-901 — Ended memberships.** *Decided 2026-12-07: the default.* Default: hidden by default and available through the status filter. Alternative: not listed at all in the overview.
- **OD-902 — Email addresses in the list.** *Decided 2026-12-07: the default.* Default: not shown; the name and TUM ID are enough to find a person, and mail comes in phase 2. Alternative: shown to maintainers.
- **OD-903 — Pending requests in the overview.** *Decided 2026-12-07: the default.* Default: not in the member list; they stay on the Requests tab.

---

## Assumptions

- Spec 007 is done for the org admin views; without it, only the project and platform admin views work.
- Spec 008 is not required; without it the "extension open" column is always false.
