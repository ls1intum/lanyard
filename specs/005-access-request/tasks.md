# Tasks: Access Request and Approval (C3)

**Input**: Design documents from `specs/005-access-request/`

**Prerequisites**: [plan.md](plan.md) · [spec.md](spec.md) · [research.md](research.md) · [data-model.md](data-model.md) · [contracts/access-api.yaml](contracts/access-api.yaml) · [quickstart.md](quickstart.md); specs 001 to 004 done.

**Tests**: Every role against every endpoint, and the decision rules (picture, own request, platform admin), are required (REQ-3, ORG-7, DESIGN.md section 10).

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup

- [ ] T001 Get the URL of the AET code of conduct page from the owner (MVP.md, "Offen"; TIMELINE.md: by 07.12.2026) and set `lanyard.access.conduct-source-url`; settle OD-503 by looking at the page
- [ ] T002 [P] Add a WireMock conduct page (HTML with a `<script>`, and a Markdown variant) to `deploy/test/`

---

## Phase 2: Foundational

- [ ] T003 Write `V011__access_conduct.sql` (`conduct_acceptance`, `conduct_text_cache`)
- [ ] T004 [P] Create `access/internal/domain/ConductAcceptance.java` and `ConductText.java` with repositories
- [ ] T005 Extend `access/PermissionCheck.java` and `PermissionService.java` with `canDecide(user, project)` and `canReadRequests(user, project)`; unit tests for maintainer, own request, platform admin, provisioning maintainer

---

## Phase 3: US1 — Code of conduct

- [ ] T006 [US1] Create `access/internal/conduct/ConductFetcher.java` (HTTPS only, 10 s, 1 MB, HTTPS-only redirects) with tests against the stub
- [ ] T007 [US1] Create `access/internal/conduct/ConductSanitizer.java` (allow-list; Markdown first if OD-503 needs it) with unit tests for scripts, styles, iframes, links
- [ ] T008 [US1] Create `access/internal/conduct/ConductService.java` (current text and hash, hash check) and `access/internal/job/ConductRefreshJob.java` (start and hourly; keep the last copy)
- [ ] T009 [US1] Create `webapi/ConductController.java` (`GET /api/conduct`, `GET /api/access-periods`); integration tests including `503`

---

## Phase 4: US2 — Request

- [ ] T010 [US2] Create `access/internal/service/RequestService.java` (the checks of FR-004 with their codes; grant with `P12M`; acceptance; audit `REQUEST_SENT`)
- [ ] T011 [US2] Create `webapi/RequestController.java` with `POST /api/projects/{id}/requests`, `GET /api/me/requests`, `GET /api/requests/{id}`
- [ ] T012 [US2] Integration tests: each refusal code, stale hash, success, someone else's request `404`, a person with access to another project

**Checkpoint**: requests can be sent.

---

## Phase 5: US3 and US4 — Decision and access on GitHub

- [ ] T013 [US3] Create `access/internal/service/DecisionService.java`: `approve` (lock, state, picture, project ready; grant, membership, `ADD_MEMBER`, cancel `REMOVE_FROM_ORG`, audit) and `reject` (comment, audit)
- [ ] T014 [US3] Add `GET /api/projects/{id}/requests`, `POST /api/requests/{id}/approve`, `POST /api/requests/{id}/reject` to `webapi/RequestController.java`
- [ ] T015 [US3] Integration tests: picture not confirmed, own request, platform admin, provisioning maintainer, two concurrent approvals, rejection without and with comment, project not ready
- [ ] T016 [US4] Integration test of the developer duration rule in `MembershipLifecycle` (spec 004): join on a set day, `ends_at` 12 months later in Europe/Berlin
- [ ] T017 [US4] Contract test through the stubs: approval → invitation with `invitee_id` and the developers team; person already in the org → team membership; cancelled `REMOVE_FROM_ORG`; failed invitation → `INVITATION_EXPIRED`; deleted account → `PROVISIONING_FAILED`

**Checkpoint**: the core of the MVP works end to end against the stubs.

---

## Phase 6: US5 — The person's view

- [ ] T018 [US5] Create `webapi/MembershipController.java` (`GET /api/me/memberships` with the GitHub state from `ProvisioningCommands.tasksOf` and the invitation link)
- [ ] T019 [US5] Integration tests: each state; no decider in any response

---

## Phase 7: Client

- [ ] T020 Run `./gradlew updateApi` and `pnpm generate:api`
- [ ] T021 [P] [US2] `client/src/features/request/RequestPage.tsx` from `request.html` (conduct text, one checkbox, the period sentence; no period picker, no justification)
- [ ] T022 [P] [US5] `client/src/features/request/RequestStatusPage.tsx` from `request-status.html` and `request-rejected.html`
- [ ] T023 [P] [US5] `client/src/features/access/AccessPage.tsx` from `home.html` and `home-new.html` (memberships, requests, setup steps)
- [ ] T024 [P] [US3] `client/src/features/project/ReviewPage.tsx` from `review.html` (queue, picture, confirmation, approve, reject dialog; no end-date field)
- [ ] T025 [P] [US2] Modify `client/src/features/projects/ProjectsPage.tsx` (request button, "Requested", "Member") and `client/src/layout/ManageMenu.tsx` (pending counts, OD-502)
- [ ] T026 Component tests with axe for each page

---

## Phase 8: Polish

- [ ] T027 End-to-end test `client/e2e/request-and-approve.spec.ts`: request, approve, join with the controllable clock, check the end date; axe on each page
- [ ] T028 [P] Update `docs/user/` (request access, accept the GitHub invitation, when access ends) and `docs/maintainer/` (review a request and the picture, reject with a comment)
- [ ] T029 Run [quickstart.md](quickstart.md), including scenario 7 on staging (TIMELINE.md checkpoint 18.12.2026)

---

## Dependencies & Execution Order

- T001 has lead time; the stub page (T002) unblocks everything until then.
- US1 blocks US2 (a request needs a conduct hash). US2 blocks US3. US4 needs US3 and spec 004's lifecycle. US5 can start after US2.
- Client pages can run in parallel once T020 has generated the client.

## Implementation Strategy

US1 to US4 are the MVP's promise: a person gets GitHub access through a maintainer's decision. Finish them before US5 and the polish. TIMELINE.md gives this spec about 8 hours; the go-live on 22.12.2026 needs it complete on staging by 18.12.2026.
