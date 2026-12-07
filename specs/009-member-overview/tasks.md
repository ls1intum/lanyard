# Tasks: Member Overview

**Input**: [spec.md](spec.md) · [plan.md](plan.md) · [quickstart.md](quickstart.md); specs 001 to 006 done, spec 007 for the org admin views.

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Foundational

- [ ] T001 [P] `UserDirectory.profiles(userIds)` and `search(q)`
- [ ] T002 [P] `ProvisioningCommands.resourceStates(membershipIds)`
- [ ] T003 `MemberQueries` with filters, sort and paging; tests per filter
- [ ] T004 `PermissionCheck.requireMemberView` and the permission matrix test (developer, maintainer of another project, maintainer, org admin, org admin of another org, platform admin)

## Phase 2: US1 to US3 — The three views

- [ ] T005 [US1] `GET /api/projects/{id}/memberships`
- [ ] T006 [US2] `GET /api/organizations/{id}/memberships`
- [ ] T007 [US3] `GET /api/memberships`
- [ ] T008 `./gradlew updateApi`; regenerate the web client

## Phase 3: Web client

- [ ] T009 [US4] `MembersTable.tsx` with search, filters and pagination in the URL
- [ ] T010 [P] [US1] Members tab on the project page (skill: add-page)
- [ ] T011 [P] [US2] Org members page with the "Org admins" block
- [ ] T012 [P] [US3] "All members" for platform admins
- [ ] T013 axe checks for the three pages, light and dark, phone width

## Phase 4: Polish

- [ ] T014 Load test for SC-002
- [ ] T015 [P] Update the maintainer and admin guides in `docs/`
- [ ] T016 Run [quickstart.md](quickstart.md)
