# Data Model: TUM Sign-in and GitHub Link (C1)

**Feature**: `specs/002-tum-sign-in-github-link`
**Date**: 2026-11-27

Classes from DESIGN.md section 7.1 (`UserAccount`, `LinkedAccount`) and 7.2 (`AuditEvent`). All IDs are UUIDs; all timestamps are `timestamptz` in UTC.

---

## `user_account` (identity) — V001

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | primary key |
| `tum_id` | `varchar(32)` | no | **unique**; trimmed, lower case |
| `name` | `varchar(200)` | yes | from the token; empty for a placeholder |
| `email` | `varchar(320)` | yes | from the token |
| `picture_confirmed_at` | `timestamptz` | yes | ACC-4 |
| `offboarded_at` | `timestamptz` | yes | phase 2 (DD-40); created now so the table matches the diagram |
| `last_sign_in_at` | `timestamptz` | yes | empty for a placeholder |
| `platform_admin_at_last_sign_in` | `boolean` | no | default `false`; the copy of DD-29, never used to grant anything |
| `created_at` | `timestamptz` | no | |

A placeholder is a row with `last_sign_in_at IS NULL`. Spec 004 creates placeholders through `UserDirectory.findOrCreatePlaceholder(tumId)`.

## `linked_account` (identity) — V002

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | primary key |
| `user_id` | `uuid` | no | FK `user_account(id)` |
| `provider` | `varchar(16)` | no | `GITHUB` (`SLACK` in phase 3) |
| `external_id` | `varchar(64)` | no | the numeric GitHub user ID as text |
| `username` | `varchar(100)` | no | the GitHub login; refreshed when GitHub reports a rename |
| `linked_at` | `timestamptz` | no | |

Constraints: **unique** (`user_id`, `provider`) and **unique** (`provider`, `external_id`) (ACC-3). No update of `external_id` is ever issued; the repository offers no method for it.

## `audit_event` (platform) — V003

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | `uuid` | no | primary key |
| `occurred_at` | `timestamptz` | no | from the `Clock` |
| `actor_type` | `varchar(16)` | no | `USER`, `SYSTEM`, `GITHUB_WEBHOOK` |
| `actor_user_id` | `uuid` | yes | no FK: events outlive users (DD-41) |
| `affected_user_id` | `uuid` | yes | no FK |
| `action` | `varchar(64)` | no | for example `GITHUB_LINKED` |
| `github_org_id` | `bigint` | yes | numeric GitHub org ID; scopes the event for org admins |
| `project_id` | `uuid` | yes | scopes the event for maintainers |
| `subject_type` | `varchar(32)` | no | for example `USER`, `GRANT`, `MEMBERSHIP` |
| `subject_id` | `varchar(64)` | no | |
| `old_value` | `jsonb` | yes | configuration changes only |
| `new_value` | `jsonb` | yes | |
| `details` | `jsonb` | yes | copies of names, TUM IDs and logins, so the event stays readable (DD-41) |

Indexes: (`project_id`, `occurred_at`), (`github_org_id`, `occurred_at`), (`affected_user_id`, `occurred_at`). The table is insert-only; the application user has no `UPDATE` or `DELETE` on it except through the retention job (phase 2).

## Events of this spec

| Action | Actor | Affected | Details |
|---|---|---|---|
| `GITHUB_LINKED` | the user | the user | GitHub ID and login |
| `PLACEHOLDER_CLAIMED` | the user | the user | TUM ID, when the placeholder was created |

## `IdentityEvents`

| Event | Fields | Published | Subscribers |
|---|---|---|---|
| `GitHubAccountLinked` | `userId`, `githubUserId`, `githubLogin` | in the linking transaction | spec 004: Access queues the maintainers-team additions that waited for a GitHub account |
