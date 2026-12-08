# Feature Specification: Audit Log and Request History (OVW-4, OVW-5)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-07

**Status**: Draft

**Input**: REQUIREMENTS.md OVW-4, OVW-5, MEM-5; DESIGN.md DD-41, sections 6.4 and 6.5.

---

## Summary

On a request, the maintainer sees the requester's memberships in other projects: project, role, status and dates, no audit details (OVW-4). Maintainers read the audit log of their projects, org admins that of their orgs, platform admins all of it, with search, filters, sorting and export as CSV or JSON (OVW-5).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Other memberships on a request (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a request in the review, **Then** it lists the requester's other memberships with project, org, role, status, start, end and end reason.
2. **Given** memberships in the same project, **Then** they are listed too, marked as this project.

### User Story 2 — Audit log (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a maintainer, **When** they call `GET /api/audit-events`, **Then** they see only events of projects they maintain; an org admin also those of their orgs (including events without a project); a platform admin all.
2. **Given** filters `q` (action, subject, details), `actor`, `affectedUser`, `organization`, `project`, `action`, `from`, `to`, and `sort` (newest or oldest first), **Then** they combine with AND; pages hold at most 100 events.
3. **Given** `format=csv` or `format=json`, **Then** the filtered list is returned as a file of at most 10,000 events.
4. **Given** someone with none of these roles, **Then** `403`.
5. **Given** an event, **Then** it shows actor and affected person by name and TUM ID, or "Lanyard" for system events.

## Requirements *(mandatory)*

- **FR-001**: The scope MUST be derived from the caller's roles on every call (DD-41).
- **FR-002**: Request reviews MUST show the requester's memberships, without audit details (OVW-4).

## Open Decisions

- **OD-1501 — Export size.** *Decided 2026-12-07: the default.* Default: at most 10,000 events per export; narrow the filter for more.
