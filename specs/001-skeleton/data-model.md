# Data Model: Skeleton (C0)

**Feature**: `specs/001-skeleton`
**Date**: 2026-11-27

This spec creates no tables. It defines the configuration model: the values `Settings` reads at start (DESIGN.md DD-38, the «configuration» classes `AccessSettings` and `RetentionSettings` in the class diagrams). They are global, the same for every org, and no endpoint changes them.

---

## `lanyard.access` → `AccessSettings`

| Key | Type | Default | Used from | Notes |
|---|---|---|---|---|
| `duration-presets` | list of ISO-8601 periods | `P1M, P4M, P6M, P9M, P12M` | after the MVP | The MVP shows no presets |
| `max-duration` | ISO-8601 period | `P12M` | spec 005 | Every developer request in the MVP gets this duration, counted from joining the team (DD-6) |
| `max-appointment` | ISO-8601 period | `P12M` | spec 004 | Cap for maintainer appointments and renewals (DD-30) |
| `reminder-offsets` | list of periods | empty | phase 2 | |
| `invitation-timeout` | period | `P3D` | after the MVP | Lanyard's own timeout (DD-15); the MVP relies on GitHub's 7 days (spec 005, OD-501) |
| `conduct-source-url` | HTTPS URL | none, required | spec 005 | The owner provides it (MVP.md, "Offen") |
| `guidelines-source-url` | HTTPS URL | none, optional | phase 2 | ORG-5 |

## `lanyard.retention` → `RetentionSettings`

| Key | Type | Default | Used from |
|---|---|---|---|
| `audit-retention` | period | `P1Y` | phase 2 (the job), events are written from spec 002 |
| `request-details-retention` | period | `P1Y` | after the MVP |
| `idle-account-deletion` | period | `P2Y` | after the MVP |

## Other values read at start

| Key | Default | Used from |
|---|---|---|
| `lanyard.keycloak.issuer-uri`, `client-id`, `admin-role` (`lanyard-admin`) | none, required | spec 002 |
| `lanyard.keycloak.claims.tum-id`, `.name`, `.email`, `.roles` | see spec 002, OD-201 | spec 002 |
| `lanyard.github.api-url` | `https://api.github.com` | spec 003 (WireMock in tests) |
| `lanyard.github.web-url` | `https://github.com` | spec 002 |
| `lanyard.github.app-id`, `client-id`, `app-slug` | none, required | specs 002 and 003 |
| `lanyard.public-url` | none, required | specs 002 and 004 (callback, setup and webhook URLs) |
| `lanyard.mail.from`, `lanyard.mail.relay-host` | none, required from spec 006 | spec 006 |
| `lanyard.jobs.*` | see each spec | specs 003, 005, 006 |

## Secret files (`/run/secrets/<name>`)

| File | Used from |
|---|---|
| `keycloak-client-secret` | spec 002 |
| `github-app-private-key` | spec 003 |
| `github-app-client-secret` | spec 002 |
| `github-webhook-secret` | spec 003 |
| `db-password` | this spec |
| `mail-password` | spec 006 |
| `cookie-signing-key` | spec 002 (signs the short-lived state cookies) |

## Validation rules

- Every period is positive; `max-duration` and `max-appointment` are at most `P12M` unless the owner changes the rule (DD-6, DD-30).
- Every URL is absolute; the two source URLs and `public-url` use HTTPS (`http://localhost` is allowed in the `e2e` and `dev` profiles).
- A required value or secret that is missing stops the start with its name, never its value.
