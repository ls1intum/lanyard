# Quickstart: Expiry, Daily Retry and Error Mails (C4)

**Feature**: `specs/006-expiry-and-retry`

A validation guide on `deploy/compose.test.yaml` with the controllable clock and a GreenMail container as the mail relay.

---

## Prerequisites

Specs 001 to 005 done. In `sandbox-org`: project "Demo" with `maintainer1` (appointment until 2027-06-30) and `student1` (developer, joined 2027-01-15 10:00, so `ends_at` 2028-01-15 10:00); project "Demo 2" with `student1` as maintainer until 2027-03-31. `admin1` has signed in with an email. The clock is at 2027-01-20.

---

## Scenario 1 — Expiry of a maintainer (US1, US2)

1. Move the clock to 2027-04-01 00:30 Europe/Berlin and wait for the next hourly run (or restart the server).
2. **Expect**: `student1`'s maintainer membership in "Demo 2" is `ENDED`, `EXPIRED`; one `REMOVE_MEMBER` for `demo-2-maintainers`; **no** `REMOVE_FROM_ORG`, because `student1` is still an active developer in "Demo" (same org); audit `MEMBERSHIP_ENDED` with actor `SYSTEM`.
3. Run the job again. **Expect**: nothing changes.
4. **Expect**: "Demo 2" shows "not open: no maintainer" to `admin1`.

## Scenario 2 — Expiry of a developer and the org exit (US1, US2)

1. Move the clock to 2028-01-15 10:30.
2. **Expect**: `student1`'s developer membership is `ENDED`, `EXPIRED`; `REMOVE_MEMBER` for `demo-developers`, then `REMOVE_FROM_ORG` (lane order); the stub receives `DELETE /orgs/sandbox-org/members/octo-student1` after reading the membership role.

## Scenario 3 — Downtime (US1)

1. Stop the server; move the clock past three end dates; start the server.
2. **Expect**: the expiry job runs at start and ends all three.

## Scenario 4 — Owners (US2, US4)

1. Let a membership of `octo-owner` (an owner in the stub) expire as the last one in the org.
2. **Expect**: the `REMOVE_FROM_ORG` task ends with `SKIPPED_OWNER`; no `DELETE`; `admin1` gets "An owner of sandbox-org was not removed".

## Scenario 5 — Failed tasks (US3)

1. Let the stub answer `502` to every team removal; expire a membership; move the clock past the 6 retries.
2. **Expect**: the task is `FAILED`; within 15 minutes `admin1` and the project's maintainers get one mail "1 change on GitHub failed".
3. Move the clock to 02:00. **Expect**: the task is `PENDING` again with `attempts = 0`; audit `TASKS_REQUEUED`.
4. Let it fail again. **Expect**: a second mail after the next report.
5. Let the stub answer `204`. Move to the next 02:00. **Expect**: the task is `DONE`; no further mail.
6. Let an `ADD_MEMBER` fail with `USER_GONE`. **Expect**: not re-queued at 02:00.

## Scenario 6 — Outage (SC-005)

1. Let the stub answer `503` for 6 hours of clock time while 100 memberships expire. **Expect**: all 100 memberships `ENDED` on time; grouped mails, not 100 mails per person.
2. Restore the stub. **Expect**: all removals done within an hour of clock time after the re-queue or the regular retries.

## Scenario 7 — Admin alerts (US4)

1. Send a signed `installation` `suspended` webhook. **Expect**: one mail to `admin1`.
2. Stop the conduct stub and move the clock 24 hours. **Expect**: one mail; another 24 hours later.
