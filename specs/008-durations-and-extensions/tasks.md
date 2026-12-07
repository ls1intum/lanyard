# Tasks: Duration Choice and Extensions

**Input**: [spec.md](spec.md) · [plan.md](plan.md) · [data-model.md](data-model.md) · [quickstart.md](quickstart.md); specs 001 to 006 done.

**Tests**: date rules with the controllable clock (NFR Testability).

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Foundational

- [x] T001 Migration `014_access_grant_membership.xml` with the check constraints (skill: add-migration); backfill `membership_id` for existing `NEW` grants from `membership.grant_id`
- [x] T002 `AccessDates`: presets, custom end date, cap, extension result; unit tests for month ends, leap years, the daylight-saving change and the cap boundary

## Phase 2: US1 and US2 — Duration on request and approval

- [x] T003 [US1] `accessPeriods()` returns the configured presets; `GET /api/access-periods` test
- [x] T004 [US1] Request with `duration` or `endDate` (`oneOf`), `400`/`422` cases, in `RequestController.java` and `AccessService.java`
- [x] T005 [US1] Activation uses the preset or keeps the fixed date; integration test with a late acceptance
- [x] T006 [US2] Approval with optional `endDate`; `422 end_date_out_of_range`, `422 end_date_passed`
- [x] T007 [P] [US1] `PeriodPicker.tsx` and the request page; axe check (axe check still open)

## Phase 3: US3 and US4 — Extensions

- [x] T008 [US3] `POST /api/memberships/{id}/extension-requests` with conduct hashes; `409`/`422` cases
- [x] T009 [US4] Approve and reject extensions; `MembershipLifecycle.extend`; audit events; test that no provisioning task is queued
- [x] T010 [US4] Request views with `kind`, requested period and `currentEndsAt`
- [x] T011 [P] [US3] "Request more time" dialog on "Your access"
- [x] T012 [P] [US4] Extension label and end-date field on the review page

## Phase 4: US5 — Late extensions

- [x] T013 [US5] Expiry leaves open extensions alone (test); approval of an extension of an ended membership creates a new membership and queues `ADD_MEMBER`
- [x] T014 [US5] `409` when a newer membership exists; `422 end_date_passed` without a new date

## Phase 5: Polish

- [x] T015 `./gradlew updateApi`; regenerate the web client
- [x] T016 [P] Update the student and maintainer guides in `docs/`
- [ ] T017 Run [quickstart.md](quickstart.md)
