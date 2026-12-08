# Quickstart: Duration Choice and Extensions

**Feature**: `specs/008-durations-and-extensions`

On `deploy/compose.test.yaml` with the controllable clock. Default configuration: presets 1, 4, 6, 9, 12 months; `maxDuration` 12 months.

## Prerequisites

`sandbox-org` with project "Demo", maintainer `maintainer1`. `student1` and `student2` have linked GitHub and confirmed their picture. Clock: 2027-02-01 10:00 Europe/Berlin.

## Scenario 1 — Preset counts from joining (US1)

1. `student1` requests "Demo" with 4 months. `maintainer1` approves on 2027-02-02.
2. `student1` accepts the invitation on 2027-02-05.
3. **Expect**: `endsAt` = 2027-06-05 23:59:59 Europe/Berlin.

## Scenario 2 — Custom date and approval with another date (US1, US2)

1. `student2` requests with `endDate` 2027-12-31.
2. `maintainer1` approves with `endDate` 2027-07-31. **Expect**: `endsAt` = 2027-07-31 day end, kept although `student2` accepts 6 days later.
3. Try approving a request of 2027-02-01 with `endDate` 2028-02-02. **Expect**: `422 end_date_out_of_range`.

## Scenario 3 — Extension of an active membership (US3, US4)

1. Clock 2027-05-20. `student1` requests 1 more month. **Expect**: pending `RENEW` grant with `endsAt` 2027-07-05.
2. `maintainer1` approves. **Expect**: `endsAt` moves to 2027-07-05; no provisioning task; audit `MEMBERSHIP_EXTENDED`.

## Scenario 4 — Late extension (US5)

1. Clock 2027-07-01. `student1` requests until 2027-09-30. Nobody decides.
2. Clock 2027-07-06 00:30. **Expect**: membership `ENDED`, `EXPIRED`; extension still `PENDING`; `student1` removed from the team.
3. `maintainer1` approves. **Expect**: new membership `PROVISIONING` with `endsAt` 2027-09-30; `ADD_MEMBER` queued; `student1` is added again.
