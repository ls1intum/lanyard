# Tasks: Organizations, Projects and Maintainers (C2, part 2)

**Input**: Design documents from `specs/004-orgs-projects-maintainers/`

**Prerequisites**: [plan.md](plan.md) · [spec.md](spec.md) · [research.md](research.md) · [data-model.md](data-model.md) · [contracts/organization-api.yaml](contracts/organization-api.yaml) · [quickstart.md](quickstart.md); specs 001 to 003 done (including 003's T025).

**Tests**: Every role against every endpoint (DESIGN.md section 10) and the end-date rules are required; test tasks are included per story.

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup

- [ ] T001 Write the owner tutorial text from GITHUB_APP.md section 11 into `docs/admin/install-github-app.md`; the client page shows the same text

---

## Phase 2: Foundational

- [ ] T002 Write `V008__organization_github_org.sql`, `V009__organization_project.sql`, `V010__access_grant_membership.sql` with the constraints of [data-model.md](data-model.md)
- [ ] T003 [P] Create the organization entities and repositories in `organization/internal/domain/` and `organization/internal/persistence/`
- [ ] T004 [P] Create `access/internal/domain/Grant.java`, `Membership.java` and the enums, with repositories
- [ ] T005 [P] Create `access/internal/service/EndDates.java` with unit tests (date → end of day Europe/Berlin, `P12M` from a start, caps, month ends, leap day, summer time)
- [ ] T006 Create `organization/OrganizationCatalog.java` and `organization/OrganizationEvents.java` (`TeamReady`), `access/AccessWorkflow.java`; extend `access/PermissionCheck.java` (`canSetUpProjects`, `canAppointMaintainer`, `canManageRequestsSwitch`, `isMaintainerOf`)

---

## Phase 3: US1 — Link the org and verify the installation

- [ ] T007 [US1] Create `organization/internal/service/OrgLinkService.java` (resolve, store, `409`, `422`)
- [ ] T008 [US1] Create `organization/internal/service/InstallationCheck.java` (the four checks of FR-003; store the result; register or pause the installation)
- [ ] T009 [US1] Create `organization/internal/service/ProvisioningSubscriber.java` for `InstallationChanged` and the org rename
- [ ] T010 [US1] Create `webapi/OrganizationController.java` (`GET/POST /api/organizations`, `GET /api/organizations/{id}`, `POST .../verification`, `GET .../repositories`, `GET /github/installed`)
- [ ] T011 [US1] Integration tests: link, already linked, unknown org, check passes, each failing check, made-up installation ID, suspended and unsuspended webhooks, `403` for non-admins

---

## Phase 4: US2 — Projects and teams

- [ ] T012 [US2] Create `organization/internal/service/ProjectSetupService.java`: `preview` (slugs free, parent team exists, repositories in the org, mapped elsewhere) and `create` (rows and `CREATE_TEAM` tasks)
- [ ] T013 [US2] Handle `TEAM_CREATED` (store ID and slug, queue `SET_TEAM_REPO_ROLE`, publish `TeamReady`) and `ROLE_SET` (`roles_set`) in `ProvisioningSubscriber.java`
- [ ] T014 [US2] Repository changes with preview in `ProjectSetupService.java` (`REMOVE_TEAM_REPO`, new roles, people losing access from `AccessWorkflow`)
- [ ] T015 [US2] Create `webapi/ProjectController.java` (public lists and details, create with preview, repositories, resources)
- [ ] T016 [US2] Integration tests: preview refusals and warnings, create, team outcomes, roles `push` and `maintain`, ready state, repository change preview and apply

---

## Phase 5: US3 — Maintainers and the membership lifecycle

- [ ] T017 [US3] Add `findOrCreatePlaceholder(tumId)` to `identity/UserDirectory.java`
- [ ] T018 [US3] Create `access/internal/service/MembershipLifecycle.java`: `start` from `ADDED`/`JOINED` (with the duration rule for spec 005), `fail` from `INVITATION_FAILED`/`USER_GONE`, `end(membership, reason)` with the org exit (research.md R5); unit tests for the org exit
- [ ] T019 [US3] Create `access/internal/job/OutcomeCatchUpJob.java` (every 5 minutes under `JobRunner`) and the `TaskOutcome`/`TaskFailed` subscriber that calls `MembershipLifecycle` and `markApplied`
- [ ] T020 [US3] Create `access/internal/service/AppointmentService.java` (appoint with placeholder, grant, membership, cancel pending org removal, queue if possible; renew; remove)
- [ ] T021 [US3] Create `access/internal/service/IdentitySubscriber.java` (`GitHubAccountLinked`) and `OrganizationSubscriber.java` (`TeamReady`) for the waiting additions
- [ ] T022 [US3] Create `webapi/MaintainerController.java`
- [ ] T023 [US3] Integration tests: appoint (linked, unknown TUM ID, before the teams exist), activation, renew, own renewal `403`, remove before and after joining, maintainer `403`, end dates out of range, org exit kept by another membership

---

## Phase 6: US4 and US5 — Public lists and open state

- [ ] T024 [US5] Create `access/internal/service/OpenForRequests.java` and add maintainer names and the open state to the public lists
- [ ] T025 [US5] Add `PUT /api/projects/{id}/accepts-requests` (maintainers only) with the audit of old and new value
- [ ] T026 [US4] Integration tests: lists signed out, search, no installation details for the public, reasons only for M and P

---

## Phase 7: Client

- [ ] T027 Run `./gradlew updateApi` and `pnpm generate:api`
- [ ] T028 [P] [US4] `client/src/features/projects/ProjectsPage.tsx` from `projects.html` (request button disabled until spec 005)
- [ ] T029 [P] [US1] `client/src/features/platform/OrganizationsPage.tsx`, `AddOrganizationPage.tsx` (tutorial, check result), `client/src/features/installed/InstalledPage.tsx`
- [ ] T030 [P] [US2] `client/src/features/platform/NewProjectPage.tsx` from `project-new.html` (repositories with warnings, team names, parent team, preview, confirm)
- [ ] T031 [P] [US3] `client/src/features/project/MembersPage.tsx` (maintainers panel: appoint, renew, remove for platform admins; read-only for maintainers)
- [ ] T032 [P] [US5] `client/src/features/project/ProjectSettingsPage.tsx` (requests switch, setup state, repositories for platform admins)
- [ ] T033 Component tests with axe for each page; route guards by role from `GET /api/me`

---

## Phase 8: Polish

- [ ] T034 End-to-end test `client/e2e/setup-org-and-project.spec.ts` (link, verify, create, appoint) with axe
- [ ] T035 [P] Update `docs/admin/` (link an org, create a project, appoint maintainers) and DESIGN.md section 6.3 for OD-403 and the new repositories endpoint
- [ ] T036 Run [quickstart.md](quickstart.md), including scenario 6 on the staging App

---

## Dependencies & Execution Order

- Phase 2 blocks everything. US1 blocks US2 (a project needs a verified org). US3 needs US2 for the team, but appointments can be built in parallel with US2 against a seeded project.
- T018 and T019 (the membership lifecycle) are needed by spec 005 and spec 006.
- Client pages (Phase 7) can run in parallel once T027 has generated the client.

## Implementation Strategy

Build the path admin → org → project → maintainer first (T007 to T023), because spec 005 needs a project with an active maintainer to test anything. TIMELINE.md's checkpoint for C2 is 11.12.2026.
