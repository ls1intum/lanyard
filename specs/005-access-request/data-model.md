# Data Model: Access Request and Approval (C3)

**Feature**: `specs/005-access-request`
**Date**: 2026-11-27

`Grant`, `ConductAcceptance` and `Membership` are in DESIGN.md section 7.1 (diagram 04a); `ConductTextCache` is a technical table named in section 7.5. `access_grant` and `membership` exist since spec 004.

---

## `conduct_acceptance` (access) — V011

| Column | Type | Null | Notes |
|---|---|---|---|
| `grant_id` | `uuid` | no | primary key, FK `access_grant(id)`; composition: lives and dies with the grant |
| `accepted_at` | `timestamptz` | no | |
| `conduct_source_url` | `varchar(500)` | no | |
| `conduct_sha256` | `char(64)` | no | |
| `guidelines_sha256` | `char(64)` | yes | empty in the MVP (ORG-5 is phase 2) |

Every requested grant has exactly one row (checked in code; a deferred constraint trigger is optional).

## `conduct_text_cache` (access) — V011

| Column | Type | Null | Notes |
|---|---|---|---|
| `kind` | `varchar(16)` | no | primary key: `CONDUCT` (`GUIDELINES` in phase 2) |
| `source_url` | `varchar(500)` | no | |
| `content_html` | `text` | no | sanitized |
| `sha256` | `char(64)` | no | of `content_html` |
| `fetched_at` | `timestamptz` | no | last successful fetch |
| `last_attempt_at` | `timestamptz` | no | |
| `last_error` | `varchar(500)` | yes | `NULL` after a success |

One row per kind; no older versions (DD-9).

## `access_grant` in this spec

A requested grant: `type = NEW`, `origin = REQUESTED`, `status = PENDING`, `duration = 'P12M'`, `ends_at = NULL`, `requested_at = now`. On approval: `status = APPROVED`, `decided_by_id`, `decided_at`, `membership_id`. On rejection: `status = REJECTED`, `rejection_comment`, `decided_by_id`, `decided_at`.

## `membership` in this spec

A developer membership created on approval: `role = DEVELOPER`, `status = PROVISIONING`, `starts_at = NULL`, `ends_at = NULL`. On `ADDED` or `JOINED`: `status = ACTIVE`, `starts_at = outcome time`, `ends_at = starts_at + P12M`.

## Request lifecycle (MVP)

```text
send ──▶ Grant PENDING ──approve (picture confirmed)──▶ Grant APPROVED + Membership PROVISIONING + ADD_MEMBER
                     └──reject (comment)──────────────▶ Grant REJECTED  (person sees the comment; may send again)

Membership PROVISIONING ──joined──▶ ACTIVE (ends_at = starts_at + 12 months) ──end date (spec 006)──▶ ENDED (EXPIRED)
                        ├─invitation dropped──▶ ENDED (INVITATION_EXPIRED)
                        └─account gone─────────▶ ENDED (PROVISIONING_FAILED)
```

## Audit actions of this spec

| Action | Actor | Affected | Details |
|---|---|---|---|
| `REQUEST_SENT` | the person | the person | project, conduct hash |
| `REQUEST_APPROVED` | the maintainer | the person | project, picture confirmed |
| `REQUEST_REJECTED` | the maintainer | the person | project, comment |

`MEMBERSHIP_STARTED` and `MEMBERSHIP_ENDED` come from spec 004's lifecycle.
