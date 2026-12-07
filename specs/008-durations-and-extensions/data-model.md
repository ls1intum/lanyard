# Data Model: Duration Choice and Extensions

**Feature**: `specs/008-durations-and-extensions`
**Date**: 2026-12-07

Migration `013_access_grant_membership.xml`. Additive only.

---

## `access_grant` (spec 004)

| Column | Type | Notes |
|---|---|---|
| `membership_id` | uuid, null, FK `membership(id)` | set for `RENEW` grants; for `NEW` grants set when the membership is created |

New check constraints:

- `kind = 'RENEW'` ⇒ `ends_at IS NOT NULL AND membership_id IS NOT NULL`
- `kind = 'NEW' AND origin = 'REQUESTED'` ⇒ exactly one of `duration`, `ends_at` is not null

The existing index `one_pending_request` (one `PENDING` requested grant per person and project) also covers extensions.

## `membership` (spec 004)

No new column. Transitions added:

| Transition | Trigger | Written |
|---|---|---|
| `ACTIVE` → `ACTIVE` | extension approved | `ends_at` = approved date, `grant_id` = the `RENEW` grant |
| start → `PROVISIONING` | late extension approved (DD-37) | new row, `ends_at` fixed, `grant_id` = the `RENEW` grant; `ADD_MEMBER` queued |

## Audit events

`EXTENSION_REQUESTED`, `EXTENSION_APPROVED`, `EXTENSION_REJECTED`, `MEMBERSHIP_EXTENDED` (old and new `ends_at`). Requests and approvals with a period record it in the details.
