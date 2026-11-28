# Data Model: Expiry, Daily Retry and Error Mails (C4)

**Feature**: `specs/006-expiry-and-retry`
**Date**: 2026-11-27

No new tables and no new migration. This spec changes states in tables of earlier specs.

---

## `membership` (spec 004)

| Transition | Condition | Written |
|---|---|---|
| `ACTIVE` → `ENDED` | `ends_at <= now` | `ended_at = now`, `end_reason = EXPIRED` |
| `PROVISIONING` → `ENDED` | `ends_at IS NOT NULL AND ends_at <= now` (a maintainer appointment that never started) | same |

In the same transaction: `REMOVE_MEMBER` for the team of the role (or the pending or failed `ADD_MEMBER` is cancelled), `REMOVE_FROM_ORG` if the org exit applies, and the audit event `MEMBERSHIP_ENDED` (actor `SYSTEM`, details: reason `EXPIRED`, project, role).

## `provisioning_task` (spec 003)

| Column | Set by | Meaning |
|---|---|---|
| `last_requeued_at` | re-queue job | when a `FAILED` task was last put back |
| `last_reported_at` | failure report job | when its failure was last mailed; a task is reported again when it fails after this time |

Re-queue: `status = PENDING`, `attempts = 0`, `next_attempt_at = now`, `last_requeued_at = now`, for `status = FAILED AND failure_kind <> 'USER_GONE'`.

## `job_run` (spec 003)

Job names: `expiry`, `failed-task-requeue`, `failure-report`, `admin-alerts`.

## `audit_event` (spec 002)

| Action | Actor | Details |
|---|---|---|
| `MEMBERSHIP_ENDED` | `SYSTEM` | reason `EXPIRED`, project, role |
| `TASKS_REQUEUED` | `SYSTEM` | count |

## Mail recipients

| Message | Platform admins | Maintainers of the project |
|---|---|---|
| Tasks failed (grouped) | all failures | failures of their project |
| Installation unusable | yes | no |
| Conduct page not fetched for 24 hours | yes | no |
| Owner not removed from org | yes | no |
