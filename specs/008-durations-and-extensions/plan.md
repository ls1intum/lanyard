# Implementation Plan: Duration Choice and Extensions

**Branch**: `008-durations-and-extensions` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

---

## Summary

Most of the model exists: `access_grant` has `kind` (`NEW`, `RENEW`), `duration` and `ends_at`, and `Membership.renew` exists for maintainer renewals. This spec turns on the presets, adds the date checks in one place (`AccessDates`), adds `membership_id` to the grant, and adds the extension endpoint, the late-extension path and the client pieces.

---

## Technical Context

**Language/Version**: Java 25, React 19

**Storage**: `access_grant.membership_id` (new, nullable)

**Testing**: unit tests for `AccessDates` (presets, month ends, cap, Berlin day ends, daylight-saving change); integration tests with the controllable clock for late acceptance, expiry with an open extension and late approval; client tests for the period picker

**Constraints**: every date rule in `AccessDates`; controllers and services never compute end dates themselves

---

## Constitution Check

- One place for the cap (`AccessDates.cap(requestDay)`) used by request, approval and extension ✅
- State change and provisioning task in one transaction (late extension) ✅
- No GitHub call on an extension of an active membership ✅

---

## Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── access/
│   ├── AccessWorkflow.java                     MODIFY  requestExtension(...)
│   └── internal/
│       ├── AccessDates.java                    MODIFY  presets, custom end dates, cap, extension result
│       ├── AccessGrant.java                    MODIFY  membership, requested(..., endsAt), renewal(...)
│       ├── AccessService.java                  MODIFY  presets in accessPeriods(); period on request; approve(endDate); extensions
│       ├── MembershipLifecycle.java            MODIFY  extend(active) and the late-extension path
│       └── GrantStore.java                     MODIFY  kind, requested period, current endsAt in the request views
└── webapi/internal/
    ├── RequestController.java                  MODIFY  duration | endDate; approve endDate
    ├── MembershipController.java               MODIFY  POST /api/memberships/{id}/extension-requests
    └── ConductController.java                  MODIFY  presets in access periods

server/src/main/resources/db/changelog/changes/014_access_grant_membership.xml   NEW

client/src/features/
├── requests/PeriodPicker.tsx                   NEW     presets, date field, explanation
├── requests/RequestPage.tsx                    MODIFY  uses the picker
├── access/ExtensionDialog.tsx                  NEW     picker + conduct step
├── access/YourAccessPage.tsx                   MODIFY  "Request more time", pending extensions
└── review/ApproveDialog.tsx                    MODIFY  optional end date within the cap
```

---

## Decisions

- **Day ends.** A date `D` means `D` 23:59:59.999 Europe/Berlin, stored as an instant (spec 004). A preset is added to the join instant's Berlin date, then the day end is taken.
- **Cap.** `cap(day) = endOfDay(day + maxDuration)`. The request day for an extension is the day of the extension request, not of the approval.
- **Request body.** `{ "duration": "P4M" }` or `{ "endDate": "2027-06-30" }`, as a `oneOf` in the OpenAPI document, so the generated client gets a union type.
- **Late extension.** `approve` locks the membership row. `ACTIVE` → extend; `ENDED` → new membership with the grant's (or the approval's) `endsAt`; `PROVISIONING` cannot occur, because extensions need `ACTIVE`, and a new membership in between makes approval `409`.

---

## API

| Method | Path | Who | Change |
|---|---|---|---|
| GET | `/api/access-periods` | any | `presets` filled |
| POST | `/api/projects/{id}/requests` | S | `duration` or `endDate` |
| POST | `/api/requests/{id}/approve` | M, O | optional `endDate` |
| POST | `/api/memberships/{id}/extension-requests` | S (own membership) | new |
| GET | `/api/me/requests`, `/api/projects/{id}/requests` | S; M, O, P | `kind`, `requestedDuration`, `requestedEndDate`, `currentEndsAt` |
