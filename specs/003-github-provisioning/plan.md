# Implementation Plan: GitHub Provisioning (C2, part 1)

**Branch**: `003-github-provisioning` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

The `provisioning` module gets an outbox table, a worker, a GitHub gateway with App authentication and per-task tokens, the `ResourceConnector` interface with the GitHub team connector, an invitation watcher and the webhook endpoint. Its public surface is `ProvisioningCommands` (queue, cancel, read-only GitHub queries, installation registry, outcome catch-up) and `ProvisioningEvents` (outcomes, failures, installation changes). `platform` gets the `JobRunner`.

---

## Technical Context

**Language/Version**: Java 25

**Primary Dependencies**: Spring Boot 4.1 (`RestClient`, scheduling, transactions, `@TransactionalEventListener`), Nimbus JOSE + JWT (RS256 App JWT), Jackson

**Storage**: PostgreSQL 18; tables `provisioning_task`, `webhook_delivery`, `known_installation`, `job_run`

**Testing**: unit tests for backoff, lanes, dedupe and error classification; integration tests with Testcontainers PostgreSQL for the worker queries; contract tests with WireMock for every GitHub call; a tagged staging check against the real staging App

**Performance Goals**: a due task starts within 5 seconds (poll interval); at most 4 concurrent calls per installation

**Constraints**: least privilege per task; no token persisted; idempotent calls; no calls into other modules

**Scale/Scope**: a few hundred tasks per day, bursts of about 100 at the start of a semester

---

## Constitution Check

- GitHub is changed only through provisioning, only through the outbox (DD-5) ✅
- Provisioning never calls Organization or Access Management; it publishes events (DESIGN.md section 5) ✅
- GitHub client classes only in `provisioning.internal.github` (ArchUnit rule 3) ✅
- State, not schedules: the watcher and the catch-up read stored tasks, so a missed run loses nothing ✅

---

## Project Structure

### Documentation (this feature)

```text
specs/003-github-provisioning/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/provisioning-interfaces.md   ProvisioningCommands, ProvisioningEvents, payloads
├── contracts/webhook.yaml                 POST /webhooks/github
└── checklists/requirements.md
```

### Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── provisioning/
│   ├── ProvisioningCommands.java          NEW  queue, cancelPending, unappliedOutcomes, markApplied, read-only GitHub queries, installation registry
│   ├── ProvisioningEvents.java            NEW  TaskOutcome, TaskFailed, InstallationChanged, GitHubChanged records
│   ├── TaskType.java, TaskRequest.java    NEW
│   └── internal/
│       ├── domain/ProvisioningTask.java, WebhookDelivery.java, KnownInstallation.java   NEW
│       ├── persistence/                    NEW  repositories with the SKIP LOCKED and lane queries
│       ├── service/ProvisioningCommandService.java   NEW
│       ├── worker/ProvisioningWorker.java  NEW  poll, lock, dispatch, record outcome, backoff
│       ├── worker/Backoff.java, ErrorClassifier.java NEW
│       ├── worker/InvitationWatcher.java   NEW  job every 15 minutes and on member_added
│       ├── connector/ResourceConnector.java          NEW  addMember, removeMember, listMembers
│       ├── github/GitHubAppJwt.java        NEW  RS256 App JWT
│       ├── github/InstallationTokens.java  NEW  per-task tokens, memory cache
│       ├── github/GitHubGateway.java       NEW  RestClient, concurrency, write spacing, rate limits, pagination
│       ├── github/GitHubTeamConnector.java NEW  implements ResourceConnector
│       ├── github/GitHubOperations.java    NEW  create team, repo roles, remove from org, cancel invitation, reads
│       └── webhook/WebhookController.java, WebhookSignature.java, WebhookProcessor.java  NEW
└── platform/
    ├── JobRunner.java                      NEW
    └── internal/jobs/AdvisoryLockJobRunner.java, JobRunEntity.java  NEW

server/src/main/resources/db/migration/
├── V004__provisioning_task.sql             NEW
├── V005__provisioning_webhook_delivery.sql NEW
├── V006__provisioning_known_installation.sql NEW
└── V007__platform_job_run.sql              NEW

server/src/integrationTest/java/.../provisioning/
├── ProvisioningWorkerIT.java               NEW  queue, lanes, retries, restart
├── GitHubTeamConnectorContractIT.java      NEW  WireMock, every call and error
├── WebhookIT.java                          NEW  signature, dedupe, unknown installation
└── StagingAppCheckIT.java                  NEW  tagged "staging"; GITHUB_APP.md section 13

deploy/test/github-stubs/mappings/          MODIFY  recorded from the staging App
```

**Structure Decision**: The webhook controller lives in `provisioning`, the only controller outside `webapi`, because it needs no cookie and no role (PROJECT_LAYOUT.md section 2). The CSRF filter of spec 002 exempts `/webhooks/**`.

---

## Implementation Phases

### Phase A — Tables and JobRunner

1. Migrations V004 to V007 ([data-model.md](data-model.md)).
2. `JobRunner` with `pg_try_advisory_lock` per job name and a `job_run` row per run.

### Phase B — GitHub access

3. `GitHubAppJwt` (private key from `/run/secrets/github-app-private-key`).
4. `InstallationTokens`: `POST /app/installations/{id}/access_tokens` with `permissions` and `repository_ids`; cache only the `members: write` token per installation, until 5 minutes before expiry.
5. `GitHubGateway`: base URL from configuration; per installation a semaphore of 4 and a write lock with a pause; rate-limit headers; pagination through `Link`; error mapping to `RateLimited`, `QuotaExceeded`, `NotFound`, `Unprocessable`, `Transient`.

### Phase C — Outbox and worker

6. `ProvisioningTask` entity and repository; the due-task query (see research.md R2).
7. `ProvisioningCommandService`: queue with dedupe, cancel pending, catch-up, mark applied.
8. `ProvisioningWorker`: poll every 5 seconds; per task a transaction that locks it, calls the connector or operation, records the outcome or the error; `Backoff` and `ErrorClassifier`; publish events after commit.

### Phase D — Connector and operations

9. `ResourceConnector` and `GitHubTeamConnector` (add: org membership check, then team membership or invitation; remove: team membership or invitation cancel; list: members and pending invitations of the team).
10. `GitHubOperations`: `CREATE_TEAM`, `SET_TEAM_REPO_ROLE`, `REMOVE_TEAM_REPO`, `REMOVE_FROM_ORG` (owner guard), `CANCEL_INVITATION`; reads for spec 004 (org by login, installation, repositories, team by slug).

### Phase E — Invitation watcher and webhooks

11. `InvitationWatcher` under the `JobRunner`, every 15 minutes; `wake(orgId)` from the webhook processor.
12. `WebhookController` (raw body, signature, store, `202`), `WebhookProcessor` (async; dedupe; known installations; dispatch of FR-021); daily delete of deliveries older than 7 days.

### Phase F — Staging checks and recorded stubs

13. `StagingAppCheckIT` (tag `staging`, runs only with staging credentials): the nine items of GITHUB_APP.md section 13; write the answers into GITHUB_APP.md section 13 and an ADR.
14. Record WireMock mappings from the staging runs and replace the hand-written ones of spec 001.

---

## Open Decisions to Resolve Before or During Implementation

| ID | Decision needed | Default if unresolved |
|---|---|---|
| OD-301 | Retry schedule | 6 attempts at 1, 2, 4, 8, 16, 32 minutes |
| OD-302 | Watcher interval | 15 minutes plus webhooks |
| OD-303 | Permission for team repository roles | Ask for both Members and Administration (write) until section 13, item 1 is answered |

---

## Complexity Tracking

| Addition | Why it is needed | Simpler alternative rejected because |
|---|---|---|
| `lane` column and "one task per lane" in the worker | An addition and a removal for the same person must not overtake each other | Dependencies between tasks need a graph; a lane per org and person is one column and one `NOT EXISTS` |
| `outcome` and `outcome_applied_at` on the task (not in diagram 04b) | Events can be lost in a restart; the stored outcome lets Access catch up (PROJECT_LAYOUT.md section 2) | Relying on events alone would lose a joined person after a crash |
