# Feature Specification: Revoke, Withdraw and Justify (OVW-3, REQ-7, REQ-8)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-07

**Status**: Draft

**Input**: REQUIREMENTS.md OVW-3, REQ-7, REQ-8, MEM-5; DESIGN.md sections 6.4 and 7.4.

---

## Summary

Maintainers, the org admins of the project's org and platform admins revoke a developer membership before its end date, also while its invitation is pending (OVW-3). A user adds an optional free-text justification to a request or an extension request (REQ-7), and withdraws an open request or extension request (REQ-8).

Maintainer memberships keep ending through `DELETE /api/projects/{id}/maintainers/{userId}`.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Revoke (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a maintainer, org admin of the org or platform admin, **When** they call `POST /api/memberships/{id}/revoke` with an optional `comment` for a pending or active developer membership of the project, **Then** it ends with `REVOKED`, the removal is queued as at expiry, an open extension of it is cancelled, the person gets a mail (kind `REQUEST_DECIDED`, spec 016) and `MEMBERSHIP_REVOKED` is audited with the comment.
2. **Given** a maintainer of another project or the person themselves, **Then** `403`.
3. **Given** an ended or maintainer membership, **Then** `409`.
4. **Given** the member list (spec 009), **Then** each open developer row offers "Revoke" to those who may revoke.

### User Story 2 — Justify (Priority: P2)

**Acceptance Scenarios**:

1. **Given** the request or extension form, **When** the user enters a justification of at most 1,000 characters, **Then** it is stored with the grant and shown on the review; longer text gets `400`.
2. **Given** no justification, **Then** the request works as before.

### User Story 3 — Withdraw (Priority: P2)

**Acceptance Scenarios**:

1. **Given** an own pending request or extension request, **When** the user calls `POST /api/requests/{id}/withdraw`, **Then** it becomes `WITHDRAWN`, leaves the maintainers' queue and `REQUEST_WITHDRAWN` is audited.
2. **Given** a decided request or someone else's, **Then** `409 not_pending` or `404`.
3. **Given** a withdrawn request, **Then** the user can request again.

## Requirements *(mandatory)*

- **FR-001**: Revocation MUST be allowed to maintainers, org admins of the org and platform admins, for pending and active developer memberships only.
- **FR-002**: A grant MUST store an optional justification (≤ 1,000 characters) shown to reviewers.
- **FR-003**: Only the requester MUST be able to withdraw, and only while the grant is `PENDING`.

## Open Decisions

- **OD-1301 — Revocation by platform admins.** *Decided 2026-12-07: the default.* Default: allowed (DESIGN.md section 6.4), although they decide no requests (ORG-7).
- **OD-1302 — Comment on revocation.** *Decided 2026-12-07: the default.* Default: optional, shown to the person in the mail.
