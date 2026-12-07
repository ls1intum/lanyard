# Data Model: Enforcement of Access (PRJ-6)

**Feature**: `specs/010-enforcement`
**Date**: 2026-12-07

Migration `015_enforcement.xml`. Additive; existing orgs get `DRY_RUN`, existing resources `reconcile = true`.

---

## `github_org` (spec 004)

| Column | Type | Notes |
|---|---|---|
| `enforcement_mode` | text, not null, default `'DRY_RUN'` | check `IN ('DRY_RUN','ENFORCING')` |

## `github_resource` (spec 004)

| Column | Type | Notes |
|---|---|---|
| `reconcile` | boolean, not null, default `true` | PRJ-8 |

## `legacy_exemption` (new, Organization Management)

| Column | Type | Notes |
|---|---|---|
| `id` | uuid | |
| `organization_id` | uuid, FK `github_org` | |
| `subject_type` | text | `TEAM` or `USER` |
| `github_id` | bigint | team ID or user ID |
| `name` | text | slug or login at creation, for display |
| `ends_at` | timestamptz | end of the chosen day, Europe/Berlin |
| `reason` | text, not null | |
| `created_by` | uuid | Lanyard user |
| `created_at`, `ended_at` | timestamptz | `ended_at` set when ended early |

Unique `(organization_id, subject_type, github_id)` where `ended_at IS NULL`.

## `reconciliation_run` (new, Enforcement)

| Column | Type | Notes |
|---|---|---|
| `id` | uuid | |
| `organization_id` | uuid | |
| `trigger` | text | `SCHEDULE`, `GITHUB_EVENT`, `MANUAL` |
| `dry_run` | boolean | mode at start, or the manual flag |
| `status` | text | `RUNNING`, `COMPLETED`, `FAILED` |
| `started_at`, `finished_at` | timestamptz | |
| `started_by` | uuid, null | for `MANUAL` |
| `error` | text, null | for `FAILED` |
| `counts` | jsonb | per kind and action |

## `reconciliation_finding` (new, Enforcement)

| Column | Type | Notes |
|---|---|---|
| `id` | uuid | |
| `run_id` | uuid, FK | |
| `kind` | text | `UNKNOWN_TEAM`, `UNMANAGED_TEAM_ACCESS`, `TEAM_DRIFT`, `UNMANAGED_COLLABORATOR`, `OUTSIDE_COLLABORATOR`, `UNMANAGED_INVITATION`, `BASE_PERMISSION`, `ORG_OWNER`, `ORG_MEMBER_WITHOUT_PROJECT` |
| `subject_type`, `subject_github_id`, `subject_name` | | team or user |
| `repository` | text, null | full name |
| `found` | text | the access found, for example `admin` |
| `planned_action` | text | the task type, or `NONE` |
| `action` | text | `REMOVED`, `ADDED`, `REPORTED`, `EXEMPTED`, `FAILED` |
| `exemption_id`, `resource_id` | uuid, null | why it was exempted |
| `task_id` | uuid, null | the queued task |

Runs and their findings are kept for 90 days, like job runs; a nightly job deletes older ones, except the latest completed dry run of each org, which the switch preview reads. The audit events of removals stay.

## `provisioning_task` (spec 003)

New types: `DELETE_TEAM`, `REMOVE_COLLABORATOR`, `REMOVE_OUTSIDE_COLLABORATOR`, `CANCEL_REPO_INVITATION`, `CANCEL_ORG_INVITATION`. Update the type check constraint.

## Audit events

`ENFORCEMENT_MODE_CHANGED`, `RESOURCE_CHECK_CHANGED` (old and new value); `EXEMPTION_ADDED`, `EXEMPTION_CHANGED`, `EXEMPTION_ENDED`; one event per enforcing action (`TEAM_DELETED`, `COLLABORATOR_REMOVED`, `INVITATION_CANCELLED`, `TEAM_ACCESS_REMOVED`, `TEAM_CORRECTED`) with run and finding.
