# Data Model: Organizations, Projects and Maintainers (C2, part 2)

**Feature**: `specs/004-orgs-projects-maintainers`
**Date**: 2026-11-27

Classes from DESIGN.md section 7.1 (diagram 04a). Associations across modules are ID columns without foreign keys (DESIGN.md section 7.5).

---

## Organization Management — V008, V009

### `github_org`

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | primary key |
| `github_org_id` | `bigint` | no | **unique**; numeric GitHub ID |
| `login` | `varchar(100)` | no | updated on rename |
| `installation_id` | `bigint` | yes | set once the check passed; the org is usable while set and the last check passed |
| `last_check_at` | `timestamptz` | yes | *added* |
| `last_check_problem` | `varchar(32)` | yes | *added*: `NOT_INSTALLED`, `WRONG_ACCOUNT`, `SUSPENDED`, `NOT_ALL_REPOSITORIES`, `MISSING_PERMISSIONS`; `NULL` = passed |
| `created_at` | `timestamptz` | no | |

### `project`

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | |
| `name` | `varchar(100)` | no | **unique** |
| `description` | `text` | no | |
| `accepts_requests` | `boolean` | no | default `true` (OD-404) |
| `created_at` | `timestamptz` | no | |

### `resource`, `github_resource`

| Table | Column | Type | Null | Notes |
|---|---|---|---|---|
| `resource` | `id` | `uuid` | no | |
| | `project_id` | `uuid` | no | FK `project`; **unique** (`project_id`, `kind`) |
| | `kind` | `varchar(16)` | no | `GITHUB` (`SLACK`, `MONITORING` later) |
| `github_resource` | `resource_id` | `uuid` | no | primary key, FK `resource` |
| | `github_org_ref` | `uuid` | no | FK `github_org(id)` |
| | `parent_team_id` | `bigint` | yes | GitHub team ID of the parent team |

### `github_team`

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | |
| `resource_id` | `uuid` | no | FK `github_resource`; **unique** (`resource_id`, `role`) |
| `role` | `varchar(16)` | no | `DEVELOPER`, `MAINTAINER` |
| `name` | `varchar(100)` | no | *added*: the name to create |
| `slug` | `varchar(100)` | no | expected slug, replaced by GitHub's |
| `github_team_id` | `bigint` | yes | set from `TEAM_CREATED` |

### `github_repository`

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | |
| `resource_id` | `uuid` | no | FK `github_resource`; **unique** (`resource_id`, `github_repo_id`) |
| `github_repo_id` | `bigint` | no | |
| `full_name` | `varchar(200)` | no | updated on rename |
| `roles_set` | `boolean` | no | *added*: both team roles confirmed (`ROLE_SET` for both) |

The resource is **ready** when both teams have a `github_team_id` and every repository has `roles_set`.

---

## Access Management — V010

### `access_grant` (`Grant`; `grant` is a reserved word in SQL)

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | |
| `type` | `varchar(8)` | no | `NEW`, `RENEW` |
| `origin` | `varchar(16)` | no | `REQUESTED`, `ASSIGNED` |
| `status` | `varchar(16)` | no | `PENDING`, `APPROVED`, `REJECTED` (`WITHDRAWN`, `CANCELLED` in phase 2) |
| `project_id` | `uuid` | no | |
| `grantee_id` | `uuid` | no | |
| `decided_by_id` | `uuid` | yes | |
| `membership_id` | `uuid` | yes | FK `membership`; set when the membership exists |
| `duration` | `varchar(16)` | yes | ISO-8601 period, for example `P12M` |
| `ends_at` | `date` | yes | |
| `rejection_comment` | `varchar(500)` | yes | |
| `requested_at` | `timestamptz` | no | for assigned grants, the time of the decision |
| `decided_at` | `timestamptz` | yes | |

Constraints (DESIGN.md section 7.5): **unique** (`grantee_id`, `project_id`) where `status = 'PENDING'`; `NOT (duration IS NOT NULL AND ends_at IS NOT NULL)`; `status <> 'REJECTED' OR rejection_comment IS NOT NULL`; `type = 'RENEW'` implies `ends_at IS NOT NULL`. In the MVP an assigned grant is always for a maintainer and always has `ends_at`; a requested grant is always for a developer (spec 005). The grant's role is therefore derived from its origin in the MVP; direct grants in phase 2 may need a `role` column.

### `membership`

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | |
| `user_id` | `uuid` | no | |
| `project_id` | `uuid` | no | |
| `role` | `varchar(16)` | no | `DEVELOPER`, `MAINTAINER` |
| `status` | `varchar(16)` | no | `PROVISIONING`, `ACTIVE`, `ENDED` |
| `starts_at` | `timestamptz` | yes | when the person joined the team |
| `ends_at` | `timestamptz` | yes | from the grant's date, or `starts_at` + duration |
| `ended_at` | `timestamptz` | yes | |
| `end_reason` | `varchar(32)` | yes | `EXPIRED`, `REVOKED`, `OFFBOARDED`, `INVITATION_EXPIRED`, `PROVISIONING_FAILED` |

Constraints: **unique** (`user_id`, `project_id`, `role`) where `status <> 'ENDED'`; `status <> 'ACTIVE' OR ends_at IS NOT NULL`; `ends_at IS NULL OR starts_at IS NULL OR ends_at > starts_at`; `status = 'ENDED'` implies `ended_at` and `end_reason`.

### Lifecycle (DESIGN.md section 7.6, MVP part)

```text
appointment (this spec) / approval (spec 005)
   └─▶ PROVISIONING ──ADDED or JOINED──────────▶ ACTIVE (starts_at; ends_at if from a duration)
           │                                       │
           ├─INVITATION_FAILED──▶ ENDED (INVITATION_EXPIRED)
           ├─USER_GONE──────────▶ ENDED (PROVISIONING_FAILED)
           └─removed────────────▶ ENDED (REVOKED) ◀─removed─┤
                                                           └─ends_at passed (spec 006)──▶ ENDED (EXPIRED)
```

---

## Events

| Event | Publisher | Fields | Subscriber |
|---|---|---|---|
| `OrganizationEvents.TeamReady` *(new)* | Organization | `projectId`, `role`, `githubTeamId`, `slug` | Access: queue waiting additions (research.md R4) |
| `IdentityEvents.GitHubAccountLinked` | Identity (spec 002) | `userId`, `githubUserId`, `githubLogin` | Access: queue waiting additions |
| `ProvisioningEvents.TaskOutcome` / `TaskFailed` | Provisioning (spec 003) | see its contract | Access: `MembershipLifecycle`; Organization: team and role outcomes |

## Audit actions of this spec

`ORG_LINKED`, `INSTALLATION_VERIFIED`, `INSTALLATION_CHECK_FAILED`, `PROJECT_CREATED`, `REPOSITORIES_CHANGED` (old and new values), `REQUESTS_SWITCHED` (old and new values), `MAINTAINER_APPOINTED`, `MAINTAINER_RENEWED`, `MAINTAINER_REMOVED`, `MEMBERSHIP_STARTED`, `MEMBERSHIP_ENDED`.
