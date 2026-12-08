# Tasks: Org Admins from GitHub Owners

**Input**: [spec.md](spec.md) · [plan.md](plan.md) · [data-model.md](data-model.md) · [quickstart.md](quickstart.md); specs 001 to 006 done.

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup

- [ ] T001 Confirm on the staging App that an installation token can list owners with `GET /orgs/{org}/members?role=admin` (GITHUB_APP.md section 13, together with item 9)

## Phase 2: Foundational

- [x] T002 Migration `013_organization_owners.xml`: `github_org_owner`, `github_org.owners_read_at` (skill: add-migration)
- [x] T003 [P] `ProvisioningCommands.listOwners` and the paginated call in `GitHubTeams.java`; stub recordings for one and three pages
- [x] T004 [P] `UserDirectory.githubUserId(userId)` and `usersByGithubIds(ids)`
- [x] T005 `GitHubOrgOwner`, its repository, and `OwnerReads` (read, diff, replace, audit `ORG_ADMIN_ADDED`/`REMOVED`)
- [x] T006 `OrganizationCatalog.isOwner`, `ownedOrgs`, `owners`, with the 24-hour cutoff (OD-702)

## Phase 3: US1 — Owners become org admins

- [x] T007 [US1] Read owners after a successful verification in `InstallationChecks.java`
- [x] T008 [US1] Nightly owner read under `JobRunner`; debounced read after `organization` webhooks in `WebhookInbox.java`
- [x] T009 [US1] `orgAdminOf` in `GET /api/me`; tests for linked, unlinked and former owners

## Phase 4: US2 — Org admins act as maintainers

- [x] T010 [US2] Org admin branch in `PermissionService.maintains`; unit tests for every role combination and for two orgs
- [x] T011 [US2] "Open for requests" counts linked org admins; `409 already_has_access` for org admins in `AccessService.java`
- [x] T012 [US2] Integration test: an org admin approves a request in a project where they hold no membership; `403` for their own request

## Phase 5: US3 — Appointments by org admins

- [x] T013 [US3] `canAppointMaintainer` for org admins; own appointment refused; maintainer refused
- [x] T014 [US3] `orgAdmins` in `GET /api/projects/{id}/maintainers`

## Phase 6: US4 — Owner list for platform admins

- [x] T015 [US4] `GET /api/organizations/{id}/admins` and `POST …/admins/refresh` in `OrganizationController.java`
- [x] T016 [US4] `./gradlew updateApi`; regenerate the web client

## Phase 7: Web client

- [x] T017 [P] "Your organizations" page and navigation entry (skill: add-page), with axe check (axe check still open)
- [x] T018 [P] Owner list on the platform admin's org page with "Read owners now"
- [x] T019 Maintainer actions visible to org admins on the project pages

## Phase 8: Polish

- [x] T020 [P] Update the admin and maintainer guides in `docs/`
- [ ] T021 Run [quickstart.md](quickstart.md) on the staging App
