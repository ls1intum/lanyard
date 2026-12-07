# Feature Specification: Org Cleanup Modes (ORG-8)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-07

**Status**: Draft

**Input**: REQUIREMENTS.md ORG-8, MEM-2, LEG-1; DESIGN.md DD-34, sections 6.3, 6.4 and 9.4; GITHUB_APP.md GA-11, GA-12.

---

## Summary

Each linked org chooses what happens to a person's org membership when their last Lanyard membership in the org ends, of either role. `AUTOMATIC` (default) removes the person from the org, as the MVP does. `MANUAL` keeps them, and the access checks of spec 010 list them for manual cleanup: org admins select people on the cleanup list and Lanyard removes them. In `AUTOMATIC` mode an enforcing check also removes leftover members whom Lanyard managed before, which empties the list after a switch from `MANUAL`. Owners are never removed (GA-12), and offboarding removes from the org in either mode (spec 012).

Out of scope: removing org members whom Lanyard never managed (they stay on the list for org admins), removal of org owners.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Keep people in the org (Priority: P1)

An org admin of an org whose members also work on things outside Lanyard switches the org to `MANUAL`. When a person's last membership ends, Lanyard removes them from the team but leaves them in the org.

**Acceptance Scenarios**:

1. **Given** a new or existing org, **Then** its cleanup mode is `AUTOMATIC`.
2. **Given** `MANUAL`, **When** the last pending or active membership of a person in the org ends by expiry, revocation or an expired invitation, **Then** the team removal is queued and no `REMOVE_FROM_ORG`.
3. **Given** `AUTOMATIC`, **Then** the removal from the org is queued as before (MEM-2).
4. **Given** an org admin, **When** they call `PUT /api/organizations/{id}/cleanup-mode` with `preview: true`, **Then** they see how many people the next enforcing check would remove after a switch to `AUTOMATIC`; without `preview` the mode is stored and audited (`CLEANUP_MODE_CHANGED`).
5. **Given** a platform admin who is no org admin, **Then** `403` (DD-42).

### User Story 2 — Clean up by hand (Priority: P1)

**Acceptance Scenarios**:

1. **Given** the latest completed check of the org, **When** an org admin or platform admin opens the cleanup list (`GET /api/organizations/{id}/cleanup-list`), **Then** they see its `ORG_MEMBER_WITHOUT_PROJECT` findings with GitHub login and whether Lanyard managed the person before.
2. **Given** an org admin, **When** they select people and confirm (`POST …/cleanup-list/removals`), **Then** a `REMOVE_FROM_ORG` task is queued for each and audited (`ORG_MEMBER_REMOVED`). People not on the latest list are refused with `422 not_on_cleanup_list`.
3. **Given** the person is an owner, **Then** the task skips them and the platform admins are told (existing owner guard).

### User Story 3 — Automatic cleanup by the check (Priority: P2)

**Acceptance Scenarios**:

1. **Given** `AUTOMATIC` and an enforcing run, **When** it finds an org member without a pending or active membership whom Lanyard managed before (any ended membership in the org), **Then** it queues `REMOVE_FROM_ORG` and records the finding as `REMOVED`.
2. **Given** a member whom Lanyard never managed, **Then** the finding stays `REPORTED`.
3. **Given** a dry run or `MANUAL`, **Then** nothing is queued; in a dry run with `AUTOMATIC` the planned action is `REMOVE_FROM_ORG`.

### Edge Cases

- Legacy exemptions do not keep anyone in the org (DD-34).
- A person with a pending `REMOVE_FROM_ORG` task is skipped by the check (spec 010 FR-010).
- A new membership approved while the removal is pending drops the removal (spec 005).

---

## Requirements *(mandatory)*

- **FR-001**: `GitHubOrg.cleanupMode` MUST be `AUTOMATIC` (default) or `MANUAL`; only org admins change it, with `preview`, and each change is audited.
- **FR-002**: Ending the last membership of a person in the org MUST queue `REMOVE_FROM_ORG` only in `AUTOMATIC`; offboarding queues it in either mode.
- **FR-003**: The cleanup list MUST be the `ORG_MEMBER_WITHOUT_PROJECT` findings of the latest completed run of the org; org admins and platform admins read it, org admins remove from it.
- **FR-004**: In `AUTOMATIC`, enforcing runs MUST remove org members without a membership whom Lanyard managed before, and report the others.
- **FR-005**: Every removal is a `ProvisioningTask` with the owner guard and an audit event.

## Success Criteria

- **SC-001**: In tests, `MANUAL` never queues `REMOVE_FROM_ORG` at the end of a membership.
- **SC-002**: No test removes an owner or a person Lanyard never managed without an org admin's selection.

## Open Decisions

- **OD-1101 — Which people the automatic check removes.** *Decided 2026-12-07: the default.* Default: only people with an ended membership in the org. Alternative: everyone without a membership.
- **OD-1102 — Platform admins on the cleanup list.** *Decided 2026-12-07: the default.* Default: they read it, only org admins remove (DD-42).
