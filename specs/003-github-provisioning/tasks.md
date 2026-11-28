# Tasks: GitHub Provisioning (C2, part 1)

**Input**: Design documents from `specs/003-github-provisioning/`

**Prerequisites**: [plan.md](plan.md) · [spec.md](spec.md) · [research.md](research.md) · [data-model.md](data-model.md) · [contracts/provisioning-interfaces.md](contracts/provisioning-interfaces.md) · [contracts/webhook.yaml](contracts/webhook.yaml) · [quickstart.md](quickstart.md); specs 001 and 002 done.

**Tests**: Contract tests for every connector and GitHub call are required (DESIGN.md section 12, NFR Testability).

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup — the App

- [ ] T001 Create or confirm the AET platform org with two owners, the staging App `lanyard-aet-staging` (GITHUB_APP.md section 2, permissions and events of section 3) and the sandbox org with the App installed on all repositories
- [ ] T002 [P] Store `github-app-private-key` and `github-webhook-secret` as secret files; add `lanyard.github.app-id`, `client-id`, `app-slug`, `api-url` to the configuration

---

## Phase 2: Foundational

- [ ] T003 Write `V004__provisioning_task.sql`, `V005__provisioning_webhook_delivery.sql`, `V006__provisioning_known_installation.sql`, `V007__platform_job_run.sql`
- [ ] T004 [P] Create `platform/JobRunner.java` and `platform/internal/jobs/AdvisoryLockJobRunner.java` with `job_run` records; integration test that two runs of one job do not overlap
- [ ] T005 [P] Create `provisioning/ProvisioningCommands.java`, `ProvisioningEvents.java`, `TaskType.java`, `TaskRequest.java` and the `TaskRequests` factories (dedupe keys and lanes of research.md R2 and R3)
- [ ] T006 [P] Create `provisioning/internal/domain/ProvisioningTask.java`, `WebhookDelivery.java`, `KnownInstallation.java` and their repositories, including the due-task query with lanes and `SKIP LOCKED`
- [ ] T007 Create `provisioning/internal/github/GitHubAppJwt.java` and `InstallationTokens.java` (token kinds of research.md R5); unit tests for JWT claims and cache expiry
- [ ] T008 Create `provisioning/internal/github/GitHubGateway.java` (RestClient, 4 concurrent per installation, write spacing, rate-limit headers, pagination, error mapping of research.md R4); unit tests with a fake server

---

## Phase 3: US1 — A queued change reaches GitHub

- [ ] T009 [US1] Create `provisioning/internal/service/ProvisioningCommandService.java` (queue with dedupe, `cancelPending`, `tasksOf`)
- [ ] T010 [US1] Create `provisioning/internal/connector/ResourceConnector.java` and `provisioning/internal/github/GitHubTeamConnector.java` (add: org membership check, team membership or invitation; remove: team membership or invitation cancel; list)
- [ ] T011 [US1] Create `provisioning/internal/github/GitHubOperations.java` (`CREATE_TEAM`, `SET_TEAM_REPO_ROLE`, `REMOVE_TEAM_REPO`, `REMOVE_FROM_ORG` with the owner guard, `CANCEL_INVITATION`)
- [ ] T012 [US1] Create `provisioning/internal/worker/ProvisioningWorker.java`, `Backoff.java`, `ErrorClassifier.java` (poll every 5 s; lock; dispatch; record outcome or error; publish after commit; paused installations wait)
- [ ] T013 [US1] Integration test `ProvisioningWorkerIT.java`: dedupe, lanes, backoff, retries exhausted, immediate failures, restart mid-task
- [ ] T014 [P] [US1] Contract test `GitHubTeamConnectorContractIT.java`: every call of GITHUB_APP.md section 6 used by the MVP, with `404`, `422`, `429`, pagination

**Checkpoint**: tasks queued in a test reach the stubs and record their outcome.

---

## Phase 4: US2 — Joined and failed invitations

- [ ] T015 [US2] Add `unappliedOutcomes` and `markApplied` to `ProvisioningCommandService`
- [ ] T016 [US2] Create `provisioning/internal/worker/InvitationWatcher.java` (under `JobRunner`, every 15 minutes; `wake(orgId)`; team membership state; failed invitations once per org)
- [ ] T017 [US2] Integration test: `INVITED` → `JOINED` via the watcher; `INVITATION_FAILED`; catch-up returns unapplied outcomes

---

## Phase 5: US3 — Least privilege

- [ ] T018 [US3] Contract test on the token requests of every task type (permissions and `repository_ids`)
- [ ] T019 [US3] Test that scans the logs and the database after the contract suite for tokens and key material (SC-003)

---

## Phase 6: US4 — Webhooks

- [ ] T020 [US4] Create `provisioning/internal/webhook/WebhookSignature.java` (constant-time HMAC) with unit tests
- [ ] T021 [US4] Create `provisioning/internal/webhook/WebhookController.java` (`POST /webhooks/github`, raw body, store, `202`/`200`/`401`) and exempt `/webhooks/**` from CSRF in `webapi/internal/security/SecurityConfig.java`
- [ ] T022 [US4] Create `provisioning/internal/webhook/WebhookProcessor.java` (async, dedupe, known installations, dispatch of FR-021, `InstallationChanged` and `GitHubChanged` events, daily delete after 7 days)
- [ ] T023 [US4] Integration test `WebhookIT.java`: wrong signature, repeat delivery, unknown installation, `member_added` wakes the watcher

---

## Phase 7: US5 — Limits

- [ ] T024 [US5] Integration test: 50 tasks for one installation never exceed 4 concurrent calls; writes are spaced; quota `422` waits until the next day without counting attempts

---

## Phase 8: Polish — staging

- [ ] T025 Add the read-only queries of FR-023 to `ProvisioningCommandService` (resolve org, find the org's installation, read installation, list repositories, find team, register, pause, unregister) with contract tests; spec 004 uses them
- [ ] T026 Create `StagingAppCheckIT.java` (tag `staging`) for GITHUB_APP.md section 13; run it on the sandbox org; write the answers into GITHUB_APP.md section 13 and `docs/adr/0003-github-app-staging-findings.md`; settle OD-303
- [ ] T027 Record WireMock mappings from the staging runs into `deploy/test/github-stubs/mappings/`
- [ ] T028 [P] Update `server/AGENTS.md` (provisioning rules: only through `ProvisioningCommands`, payload factories) and `docs/operations/` (registering the App, secrets)
- [ ] T029 Run [quickstart.md](quickstart.md)

---

## Dependencies & Execution Order

- T001 has lead time (org owners). Phases 2 to 7 can run against the stubs while it is pending; Phase 8 needs it.
- Phase 2 blocks all stories. US2 needs US1 (an `INVITED` task). US4 can run in parallel with US2 and US3.
- T025 is needed by spec 004 and should be done before it starts.

## Implementation Strategy

This is the riskiest part of the MVP, because GitHub's behaviour is only partly documented. Build against the stubs first (Phases 2 to 7), then run the staging checks (T026) as early as the App exists, and feed what they show back into the stubs. TIMELINE.md gives C2 (this spec and spec 004 together) about 9 hours, which is tight for both.
