# Implementation Plan: Organizations, Projects and Maintainers (C2, part 2)

**Branch**: `004-orgs-projects-maintainers` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

Organization Management gets GitHub orgs with the installation check, projects with their GitHub resource, teams and repositories, and the team setup through provisioning tasks. Access Management gets grants and memberships, the maintainer appointments, the common membership lifecycle (start from provisioning outcomes, end with removals and the org exit) and the "open for requests" rule. The Web API gets the public lists and the platform admin endpoints. The client gets the platform pages, the public project list and the maintainers panel.

---

## Technical Context

**Language/Version**: Java 25, TypeScript 6.0

**Primary Dependencies**: as in specs 001 to 003; no new libraries

**Storage**: PostgreSQL 18; tables `github_org`, `project`, `resource`, `github_resource`, `github_team`, `github_repository` (organization) and `access_grant`, `membership` (access)

**Testing**: unit tests for the end-date rules, the org exit and the open-for-requests rule; integration tests for every endpoint with anonymous, `student1`, a maintainer and `admin1`; contract tests through the stubs; end-to-end tests of the platform pages with axe

**Constraints**: Organization never calls Access; Provisioning never calls back; all GitHub effects as tasks in the same transaction

**Scale/Scope**: about 15 endpoints, 8 tables, 7 client pages

---

## Constitution Check

- Web API checks `PermissionCheck` before calling `OrganizationCatalog` (DESIGN.md section 5) ✅
- Organization → Access dependencies only through `OrganizationEvents` subscribers ✅ (new event `TeamReady`, research.md R4)
- Every state change with a GitHub effect writes its `ProvisioningTask` in the same transaction ✅
- No role checks in controllers; `PermissionService.canAppointMaintainer`, `canSetUpProjects`, `canManageRequestsSwitch` ✅

---

## Project Structure

### Documentation (this feature)

```text
specs/004-orgs-projects-maintainers/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/organization-api.yaml
└── checklists/requirements.md
```

### Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── webapi/
│   ├── OrganizationController.java        NEW  orgs, verification, repositories, GET /github/installed
│   ├── ProjectController.java             NEW  public lists, create with preview, repositories, accepts-requests, resources
│   └── MaintainerController.java          NEW  list, appoint, renew, remove
├── organization/
│   ├── OrganizationCatalog.java           NEW  orgs, projects, resources, setup state, team and repo data for Access
│   ├── OrganizationEvents.java            NEW  TeamReady (new), ProjectArchived/Deleted later
│   └── internal/
│       ├── domain/GitHubOrg.java, Project.java, Resource.java, GitHubResource.java, GitHubTeam.java, GitHubRepository.java  NEW
│       ├── persistence/                   NEW
│       ├── service/OrgLinkService.java    NEW  link, resolve
│       ├── service/InstallationCheck.java NEW  the four checks; register, pause
│       ├── service/ProjectSetupService.java  NEW  preview, create, team outcomes, repo changes
│       └── service/ProvisioningSubscriber.java  NEW  TEAM_CREATED, ROLE_SET, InstallationChanged, GitHubChanged
├── access/
│   ├── AccessWorkflow.java                NEW  appoint, renew, remove, maintainers of a project, open-for-requests
│   ├── PermissionCheck.java               MODIFY  maintainer checks
│   └── internal/
│       ├── domain/Grant.java, Membership.java, enums   NEW
│       ├── persistence/                   NEW
│       ├── service/AppointmentService.java          NEW
│       ├── service/MembershipLifecycle.java         NEW  start from outcomes, end routine, org exit
│       ├── service/EndDates.java                    NEW  date → timestamp, caps, duration from start
│       ├── service/OpenForRequests.java             NEW
│       ├── service/IdentitySubscriber.java          NEW  GitHubAccountLinked → queue waiting additions
│       ├── service/OrganizationSubscriber.java      NEW  TeamReady → queue waiting additions
│       └── job/OutcomeCatchUpJob.java               NEW  every 5 minutes
└── identity/UserDirectory.java            MODIFY  findOrCreatePlaceholder(tumId)

server/src/main/resources/db/migration/
├── V008__organization_github_org.sql      NEW
├── V009__organization_project.sql         NEW  project, resource, github_resource, github_team, github_repository
└── V010__access_grant_membership.sql      NEW

client/src/features/
├── projects/ProjectsPage.tsx              NEW  from mockups projects.html (request button disabled until spec 005)
├── installed/InstalledPage.tsx            NEW
├── platform/OrganizationsPage.tsx         NEW  from platform-orgs.html
├── platform/AddOrganizationPage.tsx       NEW  from add-org.html (tutorial, check result)
├── platform/NewProjectPage.tsx            NEW  from project-new.html (preview, warnings, confirm)
├── project/MembersPage.tsx                NEW  maintainers panel only, from members.html
└── project/ProjectSettingsPage.tsx        NEW  requests switch, setup state, repositories (platform admin)
```

**Structure Decision**: Grants and memberships of both roles live in `access` (DESIGN.md section 5). The membership lifecycle is built here, with maintainers, and spec 005 adds developers on top of it.

---

## Implementation Phases

### Phase A — Tables and domain

1. Migrations V008 to V010 ([data-model.md](data-model.md)).
2. Entities and repositories in `organization` and `access`; `EndDates` with unit tests (research.md R3).

### Phase B — Orgs and the installation check

3. `OrgLinkService` (resolve, store, `409`/`422`).
4. `InstallationCheck` (find the org's installation, four checks, store the result, register or pause the installation).
5. `OrganizationController`: `GET/POST /api/organizations`, `GET /api/organizations/{id}`, `POST .../verification`, `GET .../repositories`, `GET /github/installed`.
6. `ProvisioningSubscriber`: `InstallationChanged` and the org rename.

### Phase C — Projects and teams

7. `ProjectSetupService.preview` (team slugs free, parent team exists, repositories mapped elsewhere) and `create` (rows and `CREATE_TEAM` tasks).
8. On `TEAM_CREATED`: store ID and slug, queue the repository roles, publish `TeamReady`; on `ROLE_SET`: update the setup state.
9. Repository changes with preview (`PUT /api/projects/{id}/repositories`).
10. `ProjectController`: public `GET /api/projects`, `GET /api/organizations/{id}/projects`, `GET /api/projects/{id}`; `POST /api/organizations/{id}/projects`; `GET /api/projects/{id}/resources`; `PUT /api/projects/{id}/accepts-requests`.

### Phase D — Maintainers and the membership lifecycle

11. `AppointmentService`: appoint (placeholder, grant, membership, cancel pending org removal, queue the addition if possible), renew, remove.
12. `MembershipLifecycle`: `start(outcome)`, `fail(outcome)`, `end(membership, reason)` with the org exit; `OutcomeCatchUpJob`.
13. `IdentitySubscriber` and `OrganizationSubscriber` for the waiting additions.
14. `OpenForRequests` and the maintainer names for the public lists.
15. `MaintainerController` and the `PermissionService` checks.

### Phase E — Client

16. `pnpm generate:api`; the seven pages; component tests with axe.

### Phase F — Tests

17. Integration tests for every endpoint and role; contract tests through the stubs for org link, check, team creation, roles, appointment and removal; an end-to-end test of the whole setup on the test stack.

---

## Open Decisions to Resolve Before or During Implementation

| ID | Decision needed | Default if unresolved |
|---|---|---|
| OD-401 | Existing team names without takeover | Refuse; pick another name |
| OD-402 | Unaccepted invitations without Lanyard's timeout | End the membership when GitHub drops the invitation (7 days) |
| OD-403 | One call to create a project | One `POST` with `preview`; update DESIGN.md section 6.3 |
| OD-404 | Default of `acceptsRequests` | On |

---

## Complexity Tracking

| Addition | Why it is needed | Simpler alternative rejected because |
|---|---|---|
| `OrganizationEvents.TeamReady` (not in DESIGN.md section 5) | Access must queue waiting maintainer additions once the team exists, and Organization must not call Access | Access subscribing to `TEAM_CREATED` itself would race with Organization storing the team ID |
| `github_org.last_check_*` columns (not in diagram 04a) | The org page must say which installation check failed (ORG-6) | Re-running the check on every page view would call GitHub for every visitor |
