# Implementation Plan: Member Overview

**Branch**: `009-member-overview` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

---

## Summary

A read model in Access Management with three scopes (project, org, all), one query with optional filters, and the user data joined in memory from `UserDirectory`. Three endpoints, one shared table component in the web client.

---

## Technical Context

**Language/Version**: Java 25, React 19

**Storage**: no new tables. Possibly an index on `membership (project_id, ends_at)` if the plan of the project query needs it

**Testing**: permission matrix test over the three endpoints; integration test for each filter; a load test with 2,000 memberships for SC-002; client tests for the URL state

---

## Constitution Check

- Authorization through `PermissionCheck.requireMemberView(caller, scope)` ✅
- No reads of Identity's or Provisioning's tables from Access Management: user data from `UserDirectory`, resource state from `ProvisioningCommands.tasksOf` in batch ✅

---

## Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── access/
│   ├── PermissionCheck.java                    MODIFY  requireMemberView(caller, project | org | all)
│   ├── AccessWorkflow.java                     MODIFY  memberships(scope, filter, page)
│   └── internal/
│       ├── MemberQueries.java                  NEW     filtered, paged query over membership + pending RENEW
│       └── PermissionService.java              MODIFY
├── identity/UserDirectory.java                 MODIFY  profiles(userIds), search(q) → userIds
├── provisioning/ProvisioningCommands.java      MODIFY  resourceStates(membershipIds)
└── webapi/internal/MembershipController.java   MODIFY  the three GET endpoints

client/src/features/members/
├── MembersTable.tsx                            NEW     shared table, filters, pagination in the URL
├── ProjectMembersTab.tsx                       NEW
├── OrganizationMembersPage.tsx                 NEW
└── AllMembersPage.tsx                          NEW
```

---

## Decisions

- **Search by name or TUM ID.** `q` is resolved first through `UserDirectory.search(q)` to user IDs (TUM ID, name) and through linked accounts (GitHub login); the membership query then filters by those IDs. Keeps Identity's tables inside Identity.
- **Resource state.** From the newest `ADD_MEMBER` task per membership: pending with an invitation → `INVITATION_SENT`; done → `IN_TEAM`; failed → `PROBLEM`.
- **Pagination.** Offset paging with a total count; the lists are small.

---

## API

| Method | Path | Who |
|---|---|---|
| GET | `/api/projects/{id}/memberships` | M, O, P |
| GET | `/api/organizations/{id}/memberships` | O, P |
| GET | `/api/memberships` | P |

Query: `q`, `role`, `status` (repeatable), `project`, `organization`, `endsBefore`, `sort`, `page`, `size`. Response: `{ items: [...], total, page, size }`.
