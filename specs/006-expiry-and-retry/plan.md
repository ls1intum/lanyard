# Implementation Plan: Expiry, Daily Retry and Error Mails (C4)

**Branch**: `006-expiry-and-retry` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

---

## Summary

Three jobs and a mail channel. The expiry job in Access Management ends due memberships through the end routine of spec 004. The re-queue job in Enforcement puts failed provisioning tasks back once a day. The failure report job in Enforcement mails new failures every 15 minutes. Platform Services gets the `Notifier` with a mail channel for `ERROR` messages.

---

## Technical Context

**Language/Version**: Java 25

**Primary Dependencies**: Spring Boot Mail (JavaMailSender over SMTP with STARTTLS), Spring scheduling, the `JobRunner` of spec 003

**Storage**: no new tables; uses `membership`, `provisioning_task` (`last_requeued_at`, `last_reported_at`), `job_run`, `audit_event`

**Testing**: unit tests for the due selection and the org exit; integration tests with the controllable clock; GreenMail (an SMTP server in the test) for the mails; a test that runs each job twice

**Constraints**: one transaction per membership; jobs idempotent; mails grouped per recipient

**Scale/Scope**: a handful of expiries per day, bursts at the end of a semester

---

## Constitution Check

- State, not schedules: every job selects due rows; no in-memory schedule of end dates ✅
- Enforcement uses only `ProvisioningCommands`, `AccessWorkflow`, `OrganizationCatalog`, `UserDirectory`, `Notifier`, `AuditLog` (PROJECT_LAYOUT.md section 2) ✅
- Platform Services calls no other module: the callers pass the recipients' addresses to `Notifier` ✅

---

## Project Structure

### Documentation (this feature)

```text
specs/006-expiry-and-retry/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/jobs-and-mails.md
└── checklists/requirements.md
```

### Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── access/
│   ├── AccessWorkflow.java                     MODIFY  maintainers of a project (for the report)
│   └── internal/job/ExpiryJob.java             NEW     at start and hourly
├── enforcement/
│   ├── ReconciliationTrigger.java              NEW     only "re-queue now" in the MVP
│   └── internal/job/FailedTaskRequeueJob.java  NEW     daily
│   └── internal/job/FailureReportJob.java      NEW     every 15 minutes
│   └── internal/service/AdminAlerts.java       NEW     installation unusable, conduct page, owner skipped
├── provisioning/
│   └── ProvisioningCommands.java               MODIFY  failedTasks, requeueFailed, unreportedFailures, markReported
├── identity/UserDirectory.java                 MODIFY  platformAdminContacts(), contacts(userIds)
└── platform/
    ├── Notifier.java                           NEW     send(Message)
    └── internal/mail/MailChannel.java, MailTemplates.java  NEW

server/src/main/resources/mail/                 NEW     plain-text templates
server/src/integrationTest/java/.../
├── ExpiryJobIT.java                            NEW
├── FailedTaskRequeueIT.java                    NEW
└── ErrorMailIT.java                            NEW     GreenMail
```

**Structure Decision**: Expiry belongs to Access Management, which owns memberships; the re-queue and the failure report belong to Enforcement, which DESIGN.md section 5 gives the daily re-queue (the nightly reconciliation of slice 6 will take it over).

---

## Implementation Phases

### Phase A — Mail

1. `Notifier` and `MailChannel` (relay host, port, STARTTLS, sender; password from `/run/secrets/mail-password`); plain-text templates; `UserDirectory.platformAdminContacts()` and `contacts(userIds)`.

### Phase B — Expiry

2. `ExpiryJob`: at `ApplicationReadyEvent` and hourly; selects due memberships in batches (research.md R1); calls `MembershipLifecycle.end(m, EXPIRED)` per membership in its own transaction.
3. Make sure `MembershipLifecycle.end` cancels a pending or failed addition (spec 004) and that the audit actor is `SYSTEM`.

### Phase C — Re-queue and reports

4. `ProvisioningCommands`: `requeueFailed(now)` (skips `USER_GONE` and cancelled), `unreportedFailures()`, `markReported(ids)`.
5. `FailedTaskRequeueJob` (daily 02:00 Europe/Berlin), audit `TASKS_REQUEUED`.
6. `FailureReportJob` (every 15 minutes): group new failures per recipient (platform admins: all; maintainers: their projects), send, mark reported.
7. `AdminAlerts`: subscribers for `InstallationChanged` (deleted, suspended), `TaskOutcome` `SKIPPED_OWNER`, and a daily check of `conduct_text_cache.fetched_at`.

### Phase D — Tests

8. Integration tests with the controllable clock and GreenMail; the outage scenario of SC-005.

---

## Open Decisions to Resolve Before or During Implementation

| ID | Decision needed | Default if unresolved |
|---|---|---|
| OD-601 | Mail for "no maintainer left" | No mail in the MVP; shown on the platform admin pages |
| OD-602 | Grouping of error mails | One mail per recipient per 15-minute report |
| OD-603 | Time of the daily re-queue | 02:00 Europe/Berlin |

---

## Complexity Tracking

No deviations. The failure report adds a `last_reported_at` column to `provisioning_task` (spec 003, data model) instead of a separate table.
