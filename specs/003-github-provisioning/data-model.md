# Data Model: GitHub Provisioning (C2, part 1)

**Feature**: `specs/003-github-provisioning`
**Date**: 2026-11-27

`ProvisioningTask` is in DESIGN.md section 7.2 (diagram 04b). `WebhookDelivery`, `KnownInstallation` and `JobRun` are technical tables named in DESIGN.md section 7.5.

---

## `provisioning_task` (provisioning) — V004

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | primary key |
| `type` | `varchar(32)` | no | `TaskType` (DESIGN.md section 7.4); the MVP uses `ADD_MEMBER`, `REMOVE_MEMBER`, `CREATE_TEAM`, `SET_TEAM_REPO_ROLE`, `REMOVE_TEAM_REPO`, `REMOVE_FROM_ORG`, `CANCEL_INVITATION` |
| `status` | `varchar(16)` | no | `PENDING`, `DONE`, `FAILED` |
| `lane` | `varchar(100)` | no | *added*: ordering key, research.md R2 |
| `dedupe_key` | `varchar(200)` | no | research.md R3 |
| `attempts` | `integer` | no | default 0 |
| `next_attempt_at` | `timestamptz` | no | |
| `last_error` | `text` | yes | never contains tokens |
| `failure_kind` | `varchar(32)` | yes | *added*: `USER_GONE`, `TEAM_MISSING`, `PERMANENT`, `RETRIES_EXHAUSTED` |
| `payload` | `jsonb` | no | see contracts/provisioning-interfaces.md |
| `membership_id` | `uuid` | yes | no FK (another module's table) |
| `resource_id` | `uuid` | yes | no FK |
| `github_invitation_id` | `bigint` | yes | DD-21 |
| `outcome` | `varchar(32)` | yes | *added*: last outcome, FR-008 |
| `outcome_at` | `timestamptz` | yes | *added*: when it happened, for example when the person joined |
| `outcome_applied_at` | `timestamptz` | yes | *added*: set by the subscriber; `NULL` means "offer again" |
| `last_requeued_at` | `timestamptz` | yes | *added*: used by the daily re-queue in spec 006 |
| `last_reported_at` | `timestamptz` | yes | *added*: used by the failure report in spec 006 |
| `created_at` | `timestamptz` | no | |
| `done_at` | `timestamptz` | yes | |

Indexes and constraints:

- **unique** (`dedupe_key`) where `status = 'PENDING'`
- (`status`, `next_attempt_at`) for the worker
- (`lane`, `created_at`) where `status = 'PENDING'` for the lane check
- (`outcome`) where `outcome = 'INVITED'` for the watcher
- (`outcome_applied_at`) where `outcome IS NOT NULL AND outcome_applied_at IS NULL` for the catch-up

The columns marked *added* are technical and are not drawn in diagram 04b; update the diagram or mention them in DESIGN.md section 7.5 when this spec is merged.

### State transitions

```text
PENDING ──call succeeds──────────────▶ DONE   (outcome ADDED, INVITED, REMOVED, ALREADY_DONE, TEAM_CREATED, ROLE_SET, CANCELLED, SKIPPED_OWNER)
PENDING ──transient error────────────▶ PENDING (attempts + 1, next_attempt_at = now + backoff)
PENDING ──rate limit, quota, paused──▶ PENDING (attempts unchanged, next_attempt_at = when GitHub allows)
PENDING ──retries exhausted──────────▶ FAILED (failure_kind RETRIES_EXHAUSTED)
PENDING ──user gone, team missing────▶ FAILED (at once)
PENDING or FAILED ──cancelPending────▶ DONE   (outcome CANCELLED, nothing sent)
FAILED ──queued again (same key)─────▶ PENDING (attempts = 0)
DONE/INVITED ──watcher: active───────▶ DONE   (outcome JOINED, outcome_at = detection time, outcome_applied_at = NULL)
DONE/INVITED ──watcher: failed───────▶ DONE   (outcome INVITATION_FAILED, outcome_applied_at = NULL)
FAILED ──daily re-queue (spec 006)───▶ PENDING (attempts = 0, last_requeued_at = now)
```

## `webhook_delivery` (provisioning) — V005

| Column | Type | Null | Notes |
|---|---|---|---|
| `delivery_id` | `varchar(64)` | no | primary key, `X-GitHub-Delivery` |
| `event` | `varchar(64)` | no | `X-GitHub-Event` |
| `action` | `varchar(64)` | yes | from the payload |
| `installation_id` | `bigint` | yes | |
| `payload` | `jsonb` | no | |
| `received_at` | `timestamptz` | no | deleted after 7 days |
| `processed_at` | `timestamptz` | yes | |

## `known_installation` (provisioning) — V006

| Column | Type | Null | Notes |
|---|---|---|---|
| `installation_id` | `bigint` | no | primary key |
| `github_org_id` | `bigint` | no | **unique** |
| `paused` | `boolean` | no | set while the installation is deleted or suspended |
| `registered_at` | `timestamptz` | no | |

Organization Management registers a row after it verified the installation (spec 004).

## `job_run` (platform) — V007

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | |
| `job` | `varchar(64)` | no | for example `invitation-watcher` |
| `started_at` | `timestamptz` | no | |
| `finished_at` | `timestamptz` | yes | |
| `status` | `varchar(16)` | no | `RUNNING`, `COMPLETED`, `FAILED` |
| `details` | `jsonb` | yes | counts, errors |
