# Implementation Plan: Access Request and Approval (C3)

**Branch**: `005-access-request` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

Access Management gets the code of conduct (fetch, sanitize, cache, hash), conduct acceptances, requested grants for developers, the review queue, approval and rejection. Approval creates the developer membership and queues the team addition through `ProvisioningCommands`; the membership lifecycle of spec 004 makes it active and sets the end date 12 months after joining. The client gets the request, status, access and review pages.

---

## Technical Context

**Language/Version**: Java 25, TypeScript 6.0

**Primary Dependencies**: OWASP Java HTML Sanitizer (allow-list sanitizing), commonmark-java (only if the page is Markdown, OD-503); otherwise as before

**Storage**: PostgreSQL 18; new tables `conduct_acceptance`, `conduct_text_cache`

**Testing**: unit tests for the request checks, the decision rules and the hash; integration tests for every endpoint and role; a WireMock conduct page (HTML and Markdown variants); end-to-end test of the full request → approve → join path with the controllable clock

**Constraints**: GitHub ID from the stored link only; no decision without picture confirmation; one transaction per decision with its tasks

**Scale/Scope**: 9 endpoints, 2 tables, 5 client pages; tens of requests per week, bursts at the start of a semester

---

## Constitution Check

- No role checks in controllers: `PermissionService.canDecide(user, project)` (active maintainer, not the requester) ✅
- The platform admin role alone passes no decision check (ORG-7) ✅
- GitHub only through `ProvisioningCommands` ✅
- Conduct fetch: HTTPS, timeout, size limit, sanitizer (DESIGN.md section 10) ✅

---

## Project Structure

### Documentation (this feature)

```text
specs/005-access-request/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/access-api.yaml
└── checklists/requirements.md
```

### Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── webapi/
│   ├── ConductController.java             NEW  GET /api/conduct, GET /api/access-periods
│   ├── RequestController.java             NEW  create, own requests, project queue, approve, reject
│   └── MembershipController.java          NEW  GET /api/me/memberships
├── access/
│   ├── AccessWorkflow.java                MODIFY  request, decide, own requests and memberships
│   ├── PermissionCheck.java               MODIFY  canDecide, canReadRequests
│   └── internal/
│       ├── domain/ConductAcceptance.java, ConductText.java   NEW
│       ├── conduct/ConductFetcher.java    NEW  HTTPS fetch with limits
│       ├── conduct/ConductSanitizer.java  NEW  allow-list; Markdown first if needed
│       ├── conduct/ConductService.java    NEW  current text and hash; check a hash
│       ├── job/ConductRefreshJob.java     NEW  at start and hourly
│       ├── service/RequestService.java    NEW  the checks of FR-004, grant and acceptance
│       └── service/DecisionService.java   NEW  approve and reject, membership, tasks, audit
└── access/internal/service/MembershipLifecycle.java   (from spec 004; developer duration rule tested here)

server/src/main/resources/db/changelog/changes/
└── 011_access_conduct.xml               NEW

client/src/features/
├── projects/ProjectsPage.tsx              MODIFY  request button and state per project
├── request/RequestPage.tsx                NEW     from request.html, without the period picker and justification
├── request/RequestStatusPage.tsx          NEW     from request-status.html and request-rejected.html
├── access/AccessPage.tsx                  NEW     from home.html and home-new.html (memberships and requests only)
├── project/ReviewPage.tsx                 NEW     from review.html, without the end-date field
└── layout/ManageMenu.tsx                  MODIFY  pending request counts (OD-502)
```

**Structure Decision**: The conduct text lives in Access Management with the acceptances (DESIGN.md section 5: "code of conduct and acceptances").

---

## Implementation Phases

### Phase A — Conduct

1. Changelog 011 ([data-model.md](data-model.md)).
2. `ConductFetcher` (HTTPS only, 10 s timeout, 1 MB limit, redirects only to HTTPS), `ConductSanitizer`, `ConductService` (hash over the sanitized HTML), `ConductRefreshJob`.
3. `ConductController` with `GET /api/conduct` and `GET /api/access-periods`.

### Phase B — Request

4. `RequestService`: checks in the order of FR-004 (each with its code), grant with `duration = maxDuration`, `ConductAcceptance`, audit `REQUEST_SENT`.
5. `RequestController`: `POST /api/projects/{id}/requests`, `GET /api/me/requests`, `GET /api/requests/{id}`.

### Phase C — Decision

6. `PermissionService.canDecide`: active maintainer of the project and not the grantee.
7. `DecisionService.approve`: lock the grant (`SELECT … FOR UPDATE`), check state, picture, project ready; grant, membership, `ADD_MEMBER`, cancel `REMOVE_FROM_ORG`, audit `REQUEST_APPROVED`.
8. `DecisionService.reject`: comment, grant, audit `REQUEST_REJECTED`.
9. `RequestController`: `GET /api/projects/{id}/requests`, `POST /api/requests/{id}/approve`, `POST /api/requests/{id}/reject`.

### Phase D — The person's view

10. `MembershipController`: `GET /api/me/memberships` with the GitHub state from `ProvisioningCommands.tasksOf(membershipId)` and the invitation link `https://github.com/orgs/<org>/invitation`.

### Phase E — Client

11. `pnpm generate:api`; the five pages from the mockups, reduced to the MVP; component tests with axe.

### Phase F — Tests

12. Integration tests for every endpoint and role; the full path on the test stack with the controllable clock (join on a set day, check `endsAt`).

---

## Open Decisions to Resolve Before or During Implementation

| ID | Decision needed | Default if unresolved |
|---|---|---|
| OD-501 | A maintainer requesting in their own project | Refuse, `409 already_maintainer` |
| OD-502 | Telling maintainers about new requests without mail | Counts in the Manage menu and on `/access` |
| OD-503 | Format of the conduct page | Sanitized HTML; Markdown rendered first |
| OD-504 | Refresh interval | At start and hourly |

---

## Complexity Tracking

No deviations. The sanitizer is a dependency DESIGN.md section 10 asks for; the Markdown renderer is added only if the owner's page turns out to be Markdown.
