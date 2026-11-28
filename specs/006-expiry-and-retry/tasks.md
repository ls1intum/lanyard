# Tasks: Expiry, Daily Retry and Error Mails (C4)

**Input**: Design documents from `specs/006-expiry-and-retry/`

**Prerequisites**: [plan.md](plan.md) · [spec.md](spec.md) · [research.md](research.md) · [data-model.md](data-model.md) · [contracts/jobs-and-mails.md](contracts/jobs-and-mails.md) · [quickstart.md](quickstart.md); specs 001 to 005 done.

**Tests**: Time-dependent behaviour must be tested with the controllable clock (NFR Testability); test tasks are included per story.

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup

- [ ] T001 Get the TUM mail relay host, port, the AET sender address and the credentials (DESIGN.md section 13, "Mail"); add `lanyard.mail.*` and the secret file `mail-password`
- [ ] T002 [P] Add a GreenMail container to `deploy/compose.test.yaml` as the relay

---

## Phase 2: Foundational — mail

- [ ] T003 Create `platform/Notifier.java`, `platform/internal/mail/MailChannel.java` and `MailTemplates.java` with the templates of [contracts/jobs-and-mails.md](contracts/jobs-and-mails.md) in `server/src/main/resources/mail/`
- [ ] T004 [P] Add `platformAdminContacts()` and `contacts(userIds)` to `identity/UserDirectory.java`
- [ ] T005 [P] Add `requeueFailed`, `unreportedFailures`, `markReported` to `provisioning/ProvisioningCommands.java` and its service, with integration tests

---

## Phase 3: US1 and US2 — Expiry and the org exit

- [ ] T006 [US1] Create `access/internal/job/ExpiryJob.java` (at `ApplicationReadyEvent` and hourly under `JobRunner`; batches of 100; one transaction per membership; `MembershipLifecycle.end(m, EXPIRED)` with actor `SYSTEM`)
- [ ] T007 [US1] Check that `MembershipLifecycle.end` (spec 004) cancels a pending or failed `ADD_MEMBER` for `PROVISIONING` memberships; add the case if missing
- [ ] T008 [US1] Integration test `ExpiryJobIT.java`: developer and maintainer expiry, a maintainer appointment that never started, a second run changes nothing, catch-up after downtime, the project without maintainer is not open
- [ ] T009 [US2] Integration test: org exit only after the last membership of either role in the org; lane order (`REMOVE_MEMBER` before `REMOVE_FROM_ORG`); owner skipped

**Checkpoint**: access ends by itself.

---

## Phase 4: US3 — Re-queue and failure reports

- [ ] T010 [US3] Create `enforcement/internal/job/FailedTaskRequeueJob.java` (daily 02:00 Europe/Berlin; audit `TASKS_REQUEUED`) and `enforcement/ReconciliationTrigger.java` (only "re-queue now" in the MVP)
- [ ] T011 [US3] Create `enforcement/internal/job/FailureReportJob.java` (every 15 minutes; group per recipient: platform admins all, maintainers their projects; send; mark reported)
- [ ] T012 [US3] Integration test `FailedTaskRequeueIT.java` and `ErrorMailIT.java` (GreenMail): first mail, re-queue, second mail, success stops the mails, `USER_GONE` not re-queued, cancelled additions not re-queued, no tokens in mails

---

## Phase 5: US4 — Admin alerts

- [ ] T013 [US4] Create `enforcement/internal/service/AdminAlerts.java`: `InstallationChanged` deleted or suspended, `SKIPPED_OWNER`, daily check of the conduct fetch time
- [ ] T014 [US4] Integration tests for the three alerts

---

## Phase 6: Polish

- [ ] T015 Outage test of SC-005 (100 expiries, 6 hours of `503`)
- [ ] T016 [P] Update `docs/user/` (what happens at the end date), `docs/maintainer/` (error mails) and `docs/operations/` (mail relay, the jobs and their schedules)
- [ ] T017 Run [quickstart.md](quickstart.md); then lift the TIMELINE.md rule that maintainer appointments must end after the C4 go-live

---

## Dependencies & Execution Order

- T001 has lead time; GreenMail (T002) unblocks the tests.
- Phase 2 blocks Phases 4 and 5. US1 and US2 (Phase 3) need only spec 004's end routine and can start at once.

## Implementation Strategy

US1 and US2 first: they are the MVP's promise that access ends. TIMELINE.md gives this spec about 4 hours and wants it live before 22.01.2027, before the first maintainer appointment from the go-live could end.
