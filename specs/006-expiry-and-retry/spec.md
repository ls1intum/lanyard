# Feature Specification: Expiry, Daily Retry and Error Mails (C4)

**Feature Branch**: `006-expiry-and-retry`

**Created**: 2026-11-27

**Status**: Draft

**Input**: MVP.md, "Das Ende des Zugangs" and building block C4; REQUIREMENTS.md MEM-1, MEM-2, REQ-6 (errors only), NFR Reliability and Failure handling; DESIGN.md DD-5, DD-34, sections 5 (jobs), 8.3 and 11; GITHUB_APP.md GA-11, GA-12; TIMELINE.md (C4 must be live before 22.01.2027).

---

## Summary

Access ends by itself. Every hour, and at every start, the expiry job ends the memberships of both roles whose end date has passed: Lanyard removes the person from the team of their role and, if they have no other pending or active membership in the org and are not an owner, from the org. GitHub tasks that failed after all their retries are put back in the queue once a day, and the project's maintainers and the platform admins get an error mail when a task fails and every day while it keeps failing, until someone fixes the cause. Lanyard never gives up silently and never works around a failure on its own.

The go-live on 22.12.2026 can run without this spec (TIMELINE.md): a developer membership approved then ends in December 2027 at the earliest. This spec must be live before the first maintainer appointment ends, and before 22.01.2027.

Out of scope: reminders before the end date and the weekly digest (phase 2), Lanyard's own invitation timeout (after the MVP), extensions (after the MVP), the manual cleanup mode (ORG-8, phase 2), reconciliation and bypass detection (slice 6; it deletes unknown teams and removes unknown repository access, see [enforcement](../README.md#after-the-mvp-enforcement-prj-6)), metrics and alerts for the operators (slice 7).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Access ends at the end date (Priority: P1)

When a membership's end date passes, Lanyard ends it and removes the person from the team of their role on GitHub. This holds for developers (12 months after joining) and for maintainers (the date of their appointment).

**Why this priority**: MEM-2: "Ein Ablaufdatum mit automatischem Entzug" is one of the core promises of the MVP.

**Independent Test**: With the controllable clock, move past a membership's end date and watch it end and the removal reach the GitHub stub.

**Acceptance Scenarios**:

1. **Given** an active developer membership with `endsAt` in the past, **When** the expiry job runs, **Then** the membership is `ENDED` with `EXPIRED`, a `REMOVE_MEMBER` task for the developers team is queued in the same transaction, and an audit event is written.
2. **Given** an active maintainer membership whose appointment date has passed, **Then** it ends the same way and the person leaves the maintainers team; a developer membership the person holds in the same project stays.
3. **Given** a maintainer appointment that never became active (the person never linked GitHub or never accepted the invitation) and whose date has passed, **Then** it ends with `EXPIRED`, and its pending addition or invitation is cancelled.
4. **Given** the server was down for three days, **When** it starts, **Then** the job runs at once and ends everything that became due in the meantime.
5. **Given** the job runs twice in a row, **Then** the second run changes nothing.
6. **Given** a maintainer's appointment ends and it was the project's last active maintainer, **Then** the project is no longer open for requests and the platform admins see "no maintainer" on its page (spec 004).

---

### User Story 2 — The person leaves the org when they no longer need it (Priority: P1)

When a membership ends and the person has no other pending or active membership of either role in any project of that GitHub org, Lanyard removes them from the org. Owners are never removed.

**Why this priority**: MEM-2, GA-11, GA-12. Leaving a person in the org keeps their access to every repository the base permission opens.

**Independent Test**: End the last membership of a person in `sandbox-org`, then end one membership of a person who has two.

**Acceptance Scenarios**:

1. **Given** a person whose only membership in the org ends, **Then** `REMOVE_FROM_ORG` is queued after `REMOVE_MEMBER`.
2. **Given** a person with another active or pending membership in the same org (either role), **Then** no `REMOVE_FROM_ORG` is queued.
3. **Given** the person is an owner of the org, **Then** the removal task reads their role and removes nothing (`SKIPPED_OWNER`), and the platform admins are told.
4. **Given** a removal from the org is pending and a new membership of the person in that org is approved, **Then** the pending removal is cancelled (spec 005).

---

### User Story 3 — Failures are retried daily and reported until fixed (Priority: P1)

A GitHub task that failed after all its retries is reported by mail to the maintainers of its project and to the platform admins. Once a day Lanyard puts every failed task back into the queue once; if it fails again, it is reported again.

**Why this priority**: NFR Reliability and MVP.md: "Schlägt etwas bei GitHub fehl, wird die Aufgabe täglich erneut versucht. Ein Fehler bleibt also nicht unbemerkt liegen."

**Independent Test**: Let the stub fail a removal permanently, watch the mail, move the clock a day, watch the re-queue and the second mail; then fix the stub and watch the task succeed.

**Acceptance Scenarios**:

1. **Given** a task becomes `FAILED`, **When** the failure report runs (every 15 minutes), **Then** each platform admin and each active maintainer of the task's project gets one mail listing the new failures, with what failed, for whom and the last error, and a link to Lanyard.
2. **Given** failed tasks at the daily re-queue time, **Then** each is set back to `PENDING` once, with its attempts reset.
3. **Given** a re-queued task fails again, **Then** it is reported again in the next failure report.
4. **Given** the cause is fixed (GitHub reachable again), **Then** the re-queued task succeeds and is not reported any more.
5. **Given** an addition failed because the person's GitHub account is gone, **Then** it is not re-queued; the membership has ended (spec 004).
6. **Given** an addition whose membership has ended in the meantime, **Then** it is not re-queued.

---

### User Story 4 — Platform admins learn about problems that block Lanyard (Priority: P2)

Platform admins get an error mail when an org's installation becomes unusable, when the code of conduct page cannot be fetched for a day, and when Lanyard skipped removing an owner from an org.

**Why this priority**: REQ-6 (errors to platform admins) and NFR Failure handling: if a connected system cannot be reached, only the platform admins are warned.

**Independent Test**: Suspend the installation in the stub and stop the conduct stub for a day of clock time.

**Acceptance Scenarios**:

1. **Given** an installation is deleted or suspended, **Then** the platform admins get one mail naming the org and what to do.
2. **Given** the conduct page has failed to fetch for 24 hours, **Then** the platform admins get one mail, and another each day while it keeps failing.
3. **Given** a `SKIPPED_OWNER` outcome, **Then** the platform admins get one mail naming the org and the GitHub login.

---

### Edge Cases

- **GitHub is down when many memberships expire at once.** The memberships end in Lanyard at once; the removals retry with backoff and, after the retries, are reported and re-queued daily. Nobody gets new access in the meantime.
- **A person was removed from the team by hand on GitHub.** The removal counts as done (`ALREADY_DONE`).
- **The installation of the org is paused.** The removals wait (spec 003) and run once the installation is verified again; the platform admins were told by US4.
- **A platform admin has no email in Keycloak.** They are skipped; the mail goes to the others. If no platform admin has an email, the failure is logged as an error.
- **The mail relay is down.** Mails are retried with the next report; the failures stay visible in Lanyard's database and log.
- **An end date in the past is set by a renewal in between** — impossible: renewals and appointments must lie after today (spec 004).
- **Daylight saving time.** End dates are compared as instants in UTC; the expiry job's hourly run catches every end date within an hour.

---

## Requirements *(mandatory)*

### Functional Requirements

**Expiry**

- **FR-001**: An expiry job in Access Management MUST run at start and every hour, under the `JobRunner`'s advisory lock, and record each run.
- **FR-002**: It MUST end every `ACTIVE` membership of either role whose `endsAt` has passed, and every `PROVISIONING` membership with an `endsAt` that has passed, with the end reason `EXPIRED`, using the end routine of spec 004 (FR-024 there): one transaction per membership, with the team removal or the cancellation of the pending addition, the org exit and an audit event.
- **FR-003**: The job MUST select only what is due, so that a second run changes nothing, and MUST catch up after any downtime (TEC-6).
- **FR-004**: The org exit MUST queue `REMOVE_FROM_ORG` only when the person has no other `PROVISIONING` or `ACTIVE` membership of either role in a project of the same org; the removal task MUST never remove an owner (GA-12, spec 003).

**Daily re-queue**

- **FR-005**: A re-queue job in Enforcement MUST run once a day (default 02:00 Europe/Berlin) and set every `FAILED` task back to `PENDING` once, with its attempts reset and the time recorded, through `ProvisioningCommands` (DESIGN.md section 8.3).
- **FR-006**: It MUST NOT re-queue tasks that failed with `USER_GONE`, nor tasks that their owner cancelled (an addition whose membership ended is cancelled by the end routine).

**Error mails**

- **FR-007**: Platform Services MUST offer a `Notifier` with a mail channel through the TUM mail relay with the configured AET sender (DD-17); in the MVP it sends only messages of the kind `ERROR`, which nobody can switch off.
- **FR-008**: A failure report job MUST run every 15 minutes and send each recipient one mail listing the tasks that became `FAILED` since they were last reported: the platform admins for all tasks, and the active maintainers of the project for tasks of their project. Each task MUST be marked as reported, so it is mailed once per failure.
- **FR-009**: The platform admins MUST be found through the copy of the role from their last sign-in (DD-29) and the maintainers through their active memberships; the addresses MUST come from `UserDirectory`.
- **FR-010**: Platform admins MUST get an error mail when an installation becomes unusable, when the conduct page has not been fetched for 24 hours (then daily), and when an org removal was skipped for an owner.
- **FR-011**: Mails MUST contain only what the reader needs to act (project, org, GitHub login, task type, last error, link) and never tokens or secrets.

**Audit**

- **FR-012**: The expiry MUST write `MEMBERSHIP_ENDED` with the reason `EXPIRED` for each membership, with Lanyard (`SYSTEM`) as the actor; the re-queue MUST write one `TASKS_REQUEUED` event per run with the count.

### Key Entities

No new entities. The spec uses `Membership` and `Grant` (Access), `ProvisioningTask` with `last_requeued_at` and `last_reported_at` (spec 003), `JobRun` and `AuditEvent` (Platform), and the users' emails and role copy (Identity).

---

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With a controlled clock, a membership whose end date passed is ended and its removals are queued within one hour, and at the next start after downtime.
- **SC-002**: In tests, nobody who still has a pending or active membership in an org is removed from that org, and no owner is ever removed.
- **SC-003**: A permanently failing task is mailed once per failure and re-queued exactly once per day, until it succeeds.
- **SC-004**: Running the expiry job twice in a row produces no second change, no second task and no second audit event.
- **SC-005**: During a simulated GitHub outage of 6 hours with 100 due removals, every membership is ended on time in Lanyard and every removal reaches GitHub within one hour after GitHub is back.

---

## Constraints

- **State, not schedules** (DESIGN.md section 1): the jobs read what is due from the database; a missed run loses nothing.
- **Never silently, never around a failure** (NFR Reliability): failures are reported until a person fixes them; the app does not try other ways.
- **Owners are never changed** (GA-12).
- **Mails only for errors in the MVP** (MVP.md, phase 2 brings every other mail).

---

## Open Decisions

- **OD-601 — "No maintainer left" by mail.** The kind `NO_MAINTAINER` belongs to the notifications of phase 2. Default: the MVP shows it on the platform admin pages only (spec 004) and sends no mail.
- **OD-602 — Grouping of error mails.** Default: one mail per recipient per 15-minute report with all new failures, so a GitHub outage does not produce hundreds of mails.
- **OD-603 — Time of the daily re-queue.** Default: 02:00 Europe/Berlin, so the report of what failed again reaches people in the morning.

---

## Assumptions

- Specs 003 to 005 are done; the end routine and the org exit come from spec 004.
- The TUM mail relay host, the sender address and the credentials are available (DESIGN.md section 13, "Mail"); the password is the secret file `mail-password`.
- Platform admins have an email claim in their Keycloak token (spec 002, OD-201).
