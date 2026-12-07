# Data Model: Org Admins from GitHub Owners

**Feature**: `specs/007-org-admins`
**Date**: 2026-12-07

One new table and one new column, in migration `013_organization_owners.xml`. Both are additions, so the previous server version keeps running against the new schema.

---

## `github_org_owner` (new, Organization Management)

| Column | Type | Notes |
|---|---|---|
| `organization_id` | uuid, FK `github_org(id)` ON DELETE CASCADE | |
| `github_user_id` | bigint | the numeric ID; the key |
| `login` | text | refreshed with each read |

Primary key `(organization_id, github_user_id)`. Index on `github_user_id` for "which orgs does this person own".

## `github_org` (spec 004)

| Column | Type | Notes |
|---|---|---|
| `owners_read_at` | timestamptz, null | last successful owner read; null until the first one |

## Audit events

| Action | Actor | Details |
|---|---|---|
| `ORG_ADMIN_ADDED` | `SYSTEM` | org, GitHub ID and login, Lanyard user if linked |
| `ORG_ADMIN_REMOVED` | `SYSTEM` | same |

Org admins' actions (decisions, appointments) use the existing events with the org admin as actor.
