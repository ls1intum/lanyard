# Feature Specification: Deleting projects and removing organizations (PRJ-9, ORG-9)

**Feature Branch**: `specs/after-mvp`

**Created**: 2026-12-08

**Status**: Built 2026-12-08

**Input**: REQUIREMENTS.md PRJ-9 and ORG-9 (added 2026-12-08); DESIGN.md DD-35, sections 5, 6.3 and 8.6. The owner decided on 2026-12-08 that removing an org only removes it from Lanyard and drops no permission on GitHub.

---

## Summary

Platform admins delete a project, or remove an organization with all its projects from Lanyard. Both take `preview`, which reports the effects and changes nothing (DESIGN.md section 6.1).

| | Delete a project | Remove an organization |
|---|---|---|
| Endpoint | `DELETE /api/projects/{id}?preview&deleteTeams` | `DELETE /api/organizations/{id}?preview` |
| Who | Platform admins (`403` for everyone else) | Platform admins |
| Memberships of both roles | End (`REVOKED`); removal from the team of their role and, if no other membership in the org remains, from the org by its cleanup mode | Deleted without ending; nothing is removed on GitHub |
| Open requests and direct grants | Cancelled with the project | Deleted |
| GitHub teams | Kept, or deleted with `deleteTeams` (`DELETE_TEAM`) | Kept with their members and repository roles |
| Queued GitHub changes | Team setup of the project is cancelled | Every pending or failed task of the org is cancelled; invitations are no longer watched |
| Lanyard records | Project, resource, teams, repositories, grants, acceptances, memberships, reminders | The same for every project, and the org, its owners, legacy exemptions and access-check runs |
| Audit | `PROJECT_DELETED`, one `MEMBERSHIP_ENDED` per membership | `ORG_DELETED` |

Archiving (the rest of PRJ-9) is not part of this spec.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Delete a project (Priority: P1)

1. **Given** a project with active members and an open request, **When** a platform admin asks for the preview, **Then** they see the number of people who lose access, the number of open requests and the teams that `deleteTeams` would delete, and nothing changes.
2. **When** they confirm, **Then** in one transaction every membership ends, the removals and org exits are queued, the grants and memberships are deleted, and the project is gone (`404`).
3. **Given** `deleteTeams`, **Then** both created teams are deleted on GitHub; teams that GitHub has not created yet are dropped with their pending `CREATE_TEAM`.
4. **Given** the last maintainer ends this way, **Then** nobody is told that the project lacks a maintainer.

### User Story 2 — Remove an organization (Priority: P1)

1. **Given** an org with projects, members, exemptions and access-check runs, **When** a platform admin asks for the preview, **Then** they see the number of projects and of people with a pending or active membership.
2. **When** they confirm, **Then** the org and everything Lanyard stored about it are deleted, its open tasks are cancelled, and no removal is queued. People, teams and repository roles on GitHub stay as they were.
3. **Then** the org can be linked again and starts without projects.

### Edge Cases

- A team task, such as `CREATE_TEAM` or `DELETE_TEAM`, that finishes after its project was deleted is marked applied and changes nothing.
- A failure report for a task of a deleted project leaves out the project name.
- An access check of the org that is recording its findings finishes first; one that is still reading GitHub finds its run deleted and stops without queueing anything. A pending webhook-triggered check of the org is dropped.

## Requirements *(mandatory)*

- **FR-001**: Only platform admins MUST delete projects and remove organizations (DD-42).
- **FR-002**: Deleting a project MUST end its memberships and queue their removals before its teams and rows are deleted, in one transaction (DD-35).
- **FR-003**: Removing an organization MUST NOT queue any GitHub change and MUST cancel the org's open tasks.
- **FR-004**: Both MUST keep the audit log.

## Written back

On 2026-12-08: REQUIREMENTS.md ORG-9 and the phase 2 list; DESIGN.md DD-35, sections 5, 6.3 and 8.6, and the requirements trace.
