# Feature Specification: GitHub Provisioning (C2, part 1)

**Feature Branch**: `003-github-provisioning`

**Created**: 2026-11-27

**Status**: Draft

**Input**: MVP.md, "Die Entscheidung und der Zugang auf GitHub" and building block C2 (worker and GitHub team connector); REQUIREMENTS.md PRJ-10, REQ-4 and MEM-2 (the GitHub side), NFR Credential hygiene, Reliability, API limits; DESIGN.md DD-5, DD-13, DD-14, DD-19 to DD-21, DD-32, sections 5 and 9; GITHUB_APP.md sections 3 to 9 and 12 to 13.

---

## Summary

This spec builds the only path by which Lanyard changes GitHub: one GitHub App, called only by the server, only through a retried task queue (DESIGN.md section 1, idea 1).

- **Outbox.** Every change to GitHub is a provisioning task, written in the same transaction as the decision that causes it. A worker takes due tasks, calls GitHub, retries with backoff and marks a task as failed after the retry limit.
- **Connector.** The GitHub team connector adds a person to a project team (inviting them to the org with the team if they are not yet a member), removes them, and lists the members. Team creation, repository roles, removal from the org and cancelling invitations are the GitHub-specific operations the MVP needs.
- **Least privilege.** The server signs a JWT as the App and, per task, asks GitHub for an installation token with only the permissions and repositories the task needs.
- **Feedback.** The outcome of each task is stored on the task and published, so Access Management learns that a person joined a team, that an invitation failed or that a removal is done. A watcher follows open invitations until the person joins or GitHub gives up.
- **Webhooks.** A signed webhook endpoint receives GitHub's events, so a joined person is noticed within seconds; polling remains the safety net.

There are no screens. Specs 004 to 006 queue the tasks and react to their outcomes.

Out of scope: reconciliation and bypass detection (slice 6; it deletes unknown teams and removes unknown repository access, see [enforcement](../README.md#after-the-mvp-enforcement-prj-6)), team takeover (after the MVP), Slack and Keycloak connectors (phases 3 and 4), redelivery of webhooks after an outage (polling covers the MVP), the daily re-queue of failed tasks and the error mails (spec 006).

---

## User Scenarios & Testing *(mandatory)*

The "users" here are the other parts of Lanyard and the people who operate the GitHub App. Each story can be tested with the GitHub stubs and, before go-live, against the staging App in a sandbox org.

### User Story 1 — A queued change reaches GitHub reliably (Priority: P1)

When Access Management or Organization Management queues a task, the worker carries it out on GitHub. If GitHub fails, the task is retried; it never runs twice in parallel and is never lost.

**Why this priority**: Every grant and every removal in the MVP depends on it (DD-5, NFR Reliability).

**Independent Test**: Queue an `ADD_MEMBER` task for a stubbed person who is already in the org, and one for a person who is not; watch the stub receive a team membership call and an invitation.

**Acceptance Scenarios**:

1. **Given** an `ADD_MEMBER` task for a person whose org membership is active, **When** the worker runs, **Then** it adds them to the team with the team role `member`, and the task is `DONE` with the outcome `ADDED`.
2. **Given** an `ADD_MEMBER` task for a person who is not in the org, **When** the worker runs, **Then** it creates an org invitation with the person's numeric GitHub ID, the role `direct_member` and the team ID, stores the invitation ID on the task, and the task is `DONE` with the outcome `INVITED`.
3. **Given** GitHub answers `502`, **When** the worker runs, **Then** the task stays `PENDING` with one more attempt and a later `nextAttemptAt`; after the retry limit it becomes `FAILED` with the last error.
4. **Given** a task with the same dedupe key is already pending, **When** another one is queued, **Then** no second task is created.
5. **Given** a `REMOVE_MEMBER` task for someone who is no longer in the team, **When** the worker runs, **Then** the task is `DONE` with the outcome `ALREADY_DONE`.
6. **Given** an `ADD_MEMBER` and a later `REMOVE_MEMBER` for the same person in the same org, **When** both are due, **Then** the removal runs only after the addition.
7. **Given** the server restarts while a task is being processed, **When** it comes back, **Then** the task is processed again and the idempotent calls give the same result.

---

### User Story 2 — Lanyard learns when a person joined (Priority: P1)

After an invitation, the person accepts it on GitHub. Lanyard notices this and tells Access Management, which starts the membership (spec 004 and 005). If GitHub drops the invitation, Lanyard notices that too.

**Why this priority**: Access starts on the day the person joins the team (DD-6, MEM-1). Without this, no membership ever becomes active.

**Independent Test**: With an `INVITED` task, send a signed `organization` webhook with `member_added`, or let the watcher poll a stub that reports the team membership as `active`.

**Acceptance Scenarios**:

1. **Given** an invited person accepts, **When** GitHub sends the `organization` event `member_added`, **Then** within one minute the task's outcome changes to `JOINED` with the time, and a "member joined" event is published.
2. **Given** no webhook arrives, **When** the invitation watcher runs (every 15 minutes), **Then** it finds the team membership `active` and records `JOINED` the same way.
3. **Given** GitHub expired the invitation after 7 days, **When** the watcher reads the org's failed invitations, **Then** the outcome becomes `INVITATION_FAILED` and an event is published.
4. **Given** a published outcome, **When** the subscriber in Access Management has applied it, **Then** it marks the outcome as applied; an outcome that was published but not applied (for example after a crash) is offered again by the catch-up query.

---

### User Story 3 — Every call uses the least privilege (Priority: P1)

The App's private key signs short-lived JWTs. Each task gets an installation token that carries only the permissions it needs and, where it touches repositories, only those repositories.

**Why this priority**: NFR Credential hygiene, DD-20, GA-5. The App holds repository administration on all repositories of every org; a leaked token must be able to do as little as possible.

**Independent Test**: Run each task type against the stubs and check the body of each `POST /app/installations/{id}/access_tokens`.

**Acceptance Scenarios**:

1. **Given** a membership task, **When** the worker asks for a token, **Then** the request asks for `members: write` only and no repositories.
2. **Given** a `SET_TEAM_REPO_ROLE` task, **When** the worker asks for a token, **Then** it asks for `members: write` and `administration: write`, limited to the repository of the task.
3. **Given** any task, **When** it runs, **Then** no token appears in logs, in the database or in the audit log.

---

### User Story 4 — Webhooks are authentic and processed once (Priority: P2)

GitHub's webhooks are accepted only with a valid signature and only for known installations. A delivery that GitHub sends twice is processed once.

**Why this priority**: DD-14 and DESIGN.md section 10. Webhooks speed things up; a forged one must change nothing.

**Independent Test**: Send a signed, an unsigned and a repeated delivery to `/webhooks/github`.

**Acceptance Scenarios**:

1. **Given** a delivery with a wrong or missing `X-Hub-Signature-256`, **Then** the endpoint answers `401` and stores nothing.
2. **Given** a valid delivery, **Then** the endpoint stores it and answers within 10 seconds; processing happens afterwards.
3. **Given** a delivery ID or verified payload fingerprint already seen, **Then** it is answered with success and not processed again.
4. **Given** a delivery for an installation that no linked org has registered, **Then** it is logged and dropped, unless it is an `installation` event, which goes to Organization Management to check (spec 004).

---

### User Story 5 — GitHub's limits are respected (Priority: P2)

The gateway runs at most four calls at once per installation, serializes writes with a short pause, and waits as GitHub asks when it hits a rate limit or the invitation quota.

**Why this priority**: NFR API limits; the start of a semester can bring many approvals at once (GITHUB_APP.md section 9).

**Independent Test**: Let the stub answer `429` with `retry-after: 120`, and `422` for the invitation quota.

**Acceptance Scenarios**:

1. **Given** a `429` with `retry-after`, **Then** the task waits that long, and the wait does not count as a failed attempt.
2. **Given** a `422` on an invitation because of the daily quota (GitHub's message "Over invitation rate limit"), **Then** the task waits until the next day in Europe/Berlin, and the wait does not count as an attempt. **Given** any other `422` on an invitation, **Then** the task does not wait: it fails or is retried as FR-011 says.
3. **Given** 50 approvals at once, **Then** at most four calls run at the same time for that installation and the writes are spaced.
4. **Given** a `403` without `retry-after`, with `x-ratelimit-remaining` above `0` and without a message about a rate limit (a missing permission, an IP allow list), **Then** the installation is not paused and the task fails at once as `PERMANENT` and is reported (spec 006).

---

### Edge Cases

- **The person's GitHub account was deleted or cannot be invited.** The user lookup or team call fails with `404`, or the invitation fails with a `422` about the invitee. The task fails at once (no retries) with the failure kind `USER_GONE`; Access Management ends the membership with `PROVISIONING_FAILED` (spec 004).
- **A project team was deleted by hand.** Team calls return `404`; the task fails with `TEAM_MISSING` and is reported (spec 006). Recreating the team is after the MVP.
- **The installation was deleted or suspended.** Tasks of that installation pause; they keep their place and use no attempts until the installation is verified again (GITHUB_APP.md section 5).
- **The person to remove from the org is an owner.** The connector reads the person's org role first and does nothing for an owner; the outcome is `SKIPPED_OWNER` (GA-12). The MVP does not read owners otherwise, so this check is the only guard.
- **Team membership answers `pending`.** The person has an open org invitation; the outcome is `INVITED` and the watcher follows it.
- **The org was renamed.** The stored login is updated from the `organization` event; tasks use the numeric org ID to find the current login.
- **A webhook arrives before the transaction that queued the task has committed.** Nothing is lost: the watcher and the catch-up query pick it up.
- **A login was renamed.** Tasks carry the numeric GitHub ID; calls that need the login use the login stored when the task was queued, and on `404` the connector reads the current login by ID once.

---

## Requirements *(mandatory)*

### Functional Requirements

**Outbox and worker**

- **FR-001**: Every change to GitHub MUST be a `ProvisioningTask`, queued through `ProvisioningCommands` in the same transaction as the domain change that causes it (DD-5).
- **FR-002**: A task MUST carry its type, status (`PENDING`, `DONE`, `FAILED`), attempts, next attempt time, last error, a JSON payload with everything the call needs (GitHub org ID and login, installation ID, team ID and slug, repository, GitHub user ID and login), a dedupe key, a lane, and, where it has them, its membership and resource.
- **FR-003**: Queuing a task whose dedupe key matches a `PENDING` task MUST return the existing task instead of creating another; if it matches a `FAILED` task, that task MUST be set back to `PENDING` with its attempts reset, so there is never more than one open task per key.
- **FR-004**: `ProvisioningCommands` MUST let a caller cancel a `PENDING` or `FAILED` task by its dedupe key (used to drop a pending removal from the org when a new membership is approved, spec 005, and to drop the addition of a membership that ended, spec 004).
- **FR-005**: The worker MUST take due tasks with `FOR UPDATE SKIP LOCKED`, at most one task per lane at a time and in the order they were queued, so that tasks for the same person in the same org never overtake each other.
- **FR-006**: A failed call MUST be retried with exponential backoff (default 1, 2, 4, 8, 16 and 32 minutes); after the last attempt the task MUST be `FAILED` with the last error. Errors that cannot succeed by retrying (`USER_GONE`, `TEAM_MISSING`) MUST fail the task at once.
- **FR-007**: Waiting for a rate limit, the invitation quota or a paused installation MUST NOT count as an attempt.
- **FR-008**: The outcome of a task (`ADDED`, `INVITED`, `JOINED`, `INVITATION_FAILED`, `REMOVED`, `ALREADY_DONE`, `TEAM_CREATED`, `ROLE_SET`, `CANCELLED`, `SKIPPED_OWNER`) MUST be stored on the task with its time and published as a `ProvisioningEvents` event after the commit; a `FAILED` task MUST publish a failure event with its failure kind.
- **FR-009**: Subscribers MUST mark an outcome as applied through `ProvisioningCommands`; a catch-up query MUST return the outcomes not yet applied, so a lost event loses nothing (PROJECT_LAYOUT.md section 2).

**GitHub team connector and operations**

- **FR-010**: A `ResourceConnector` interface MUST offer add a member, remove a member and list the members; the worker MUST choose the connector by the resource kind, and the GitHub team connector MUST be the first (PRJ-10, GA-9).
- **FR-011**: Adding a member MUST add a person whose org membership is active to the team with the team role `member`, and MUST invite anyone else with `POST /orgs/{org}/invitations` using the numeric user ID, `role: direct_member` and the team ID, storing the invitation ID (DD-21, GA-6). It MUST never use the team role `maintainer`. A `422` on the invitation MUST be classified by GitHub's error message: the daily invitation quota ("Over invitation rate limit") waits until the next day in Europe/Berlin without counting an attempt; a person who is already in the org or already invited counts an attempt and is retried; an invitee GitHub refuses fails at once with `USER_GONE`; any other `422` fails at once as `PERMANENT`.
- **FR-012**: Removing a member MUST remove the person from the team; deleting the team membership also removes a pending one, so the team drops out of a pending invitation. It MUST cancel the pending invitation only when the task carries the invitation ID, which Access Management sets only when no other `PROVISIONING` or `ACTIVE` membership of the person in the same org remains (an invitation sent for one project can be what another project's membership waits for). Leaving the org MUST be a separate `REMOVE_FROM_ORG` task.
- **FR-013**: `REMOVE_FROM_ORG` MUST first read the person's org membership and do nothing for an owner (org role `admin`, `SKIPPED_OWNER`, GA-12). Otherwise it MUST call `DELETE /orgs/{org}/memberships/{user}`, which removes an active member and cancels a pending invitation alike.
- **FR-014**: `CREATE_TEAM` MUST create a visible (`closed`) team with the given name and optional parent team and record its ID and slug in the outcome. `SET_TEAM_REPO_ROLE` MUST give a team `push` or `maintain` on a repository; `REMOVE_TEAM_REPO` MUST take it away.
- **FR-015**: List calls MUST follow pagination to the end. "Already done" and "already gone" MUST count as success.

**Watching invitations**

- **FR-016**: An invitation watcher MUST check every task with the outcome `INVITED`: on an `organization` `member_added` webhook for that org, and at least every 15 minutes. If the person's team membership is `active`, the outcome becomes `JOINED`; if the invitation is among the org's failed invitations, `INVITATION_FAILED`.

**Authentication**

- **FR-017**: The server MUST sign App JWTs with RS256 (`iss` the client ID, `iat` 60 seconds in the past, `exp` at most 10 minutes ahead) and use them only for App-level calls.
- **FR-018**: Every installation token MUST be requested for one kind of task with only the permissions of GITHUB_APP.md section 4 and, where repositories are touched, only those repositories. Tokens MUST be held in memory only, until shortly before they expire, and MUST NOT be logged or stored.

**Webhooks**

- **FR-019**: `POST /webhooks/github` MUST check `X-Hub-Signature-256` over the raw body with a constant-time comparison before parsing, answer `401` otherwise, store the delivery, and answer within 10 seconds.
- **FR-020**: Deliveries MUST be deduplicated by event delivery ID and verified payload fingerprint. IDs and fingerprints MUST be retained after clearing bodies seven days after completion or the final failure. Deliveries are dispatched for registered installations, except `installation` and `installation_repositories`, which are handed to Organization Management for verification. A delivery that fails MUST back off without blocking others and be parked after five failed attempts.
- **FR-021**: In the MVP, the webhook MUST act on `installation`, `organization` (`member_added`: wake the watcher; `renamed`: report the new login) and `repository` (`renamed`: report the new name). Other events MUST be stored and recorded as "GitHub changed" for the reconciliation that comes after the MVP.

**Gateway and jobs**

- **FR-022**: The gateway MUST run at most 4 calls at once per installation, serialize writes with a pause (default 1 second), pause when `x-ratelimit-remaining` falls below a reserve, and on a rate limit wait for `retry-after`, else until `x-ratelimit-reset`, else at least a minute (GITHUB_APP.md section 9). A rate limit is every `429`, and a `403` that has `retry-after`, has `x-ratelimit-remaining: 0`, or names a (secondary) rate limit in its message. GitHub sends `x-ratelimit-reset` on every response, so any other `403` MUST NOT pause the installation: it is a missing permission and MUST fail the task at once as `PERMANENT`.
- **FR-023**: `ProvisioningCommands` MUST offer the read-only calls that Organization Management needs in spec 004: resolve an org by login, find the installation of an org (`GET /orgs/{org}/installation` with the App JWT), read an installation, list the installation's repositories, find a team by slug, and register, pause or unregister an installation.
- **FR-024**: Platform Services MUST offer a `JobRunner` that runs each scheduled job under a PostgreSQL advisory lock and records each run.

### Key Entities

- **ProvisioningTask** *(new)*: the outbox row: type, status, lane, dedupe key, attempts, timing, payload, invitation ID, outcome and when it was applied.
- **WebhookDelivery** *(new, technical)*: a stored delivery with a temporary payload and durable deduplication metadata.
- **KnownInstallation** *(new, technical)*: an installation that a verified org registered, with a pause flag.
- **JobRun** *(new, technical)*: one run of a scheduled job.

---

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With GitHub available, a queued `ADD_MEMBER` reaches GitHub within 1 minute.
- **SC-002**: A person who accepts an invitation is recorded as joined within 1 minute when the webhook arrives, and within 15 minutes without it.
- **SC-003**: No installation token, App JWT or private key appears in the logs or the database after the full contract test suite (checked by a test that scans both).
- **SC-004**: A delivery sent twice is processed once; a forged delivery changes nothing.
- **SC-005**: Contract tests cover every GitHub call the MVP uses, including `404`, `422`, `429`, `403` with `retry-after`, and pagination.
- **SC-006**: Killing the server during a burst of 100 tasks loses none of them, and none is carried out twice in a way that GitHub would see as two changes.
- **SC-007**: The checks of GITHUB_APP.md section 13 are run on the staging App and their answers recorded before spec 004 is built.

---

## Constraints

- **One path to GitHub**: no other code calls GitHub's write endpoints (ArchUnit rule 3: GitHub client classes only in `provisioning.internal.github`, with the one exception of the sign-in in spec 002).
- **No callbacks into other modules**: Provisioning publishes events; it never calls Access or Organization Management (DESIGN.md section 5).
- **Owners are never changed** (GA-12).
- **The App is installed on all repositories** of an org (DD-13); tokens limit the reach per task.

---

## Open Decisions

- **OD-301 — Retry schedule.** Default: 6 attempts at 1, 2, 4, 8, 16 and 32 minutes (about an hour), then `FAILED`; spec 006 re-queues failed tasks once a day.
- **OD-302 — Invitation watcher interval.** Default: every 15 minutes, plus on each `member_added` webhook.
- **OD-303 — Which permission the team repository call needs** (GITHUB_APP.md section 13, item 1). Default: request both Members (write) and Administration (write) for `SET_TEAM_REPO_ROLE` until the staging App shows which one GitHub enforces.

---

## Assumptions

- The staging GitHub App and a sandbox org with two owners exist (TIMELINE.md: AET org owners, by 30.11.2026), and the App's private key and webhook secret are secret files.
- The VM is reachable from GitHub for webhooks; if not, polling keeps the MVP working with delays of up to 15 minutes (DESIGN.md section 14).
- One server instance runs; `SKIP LOCKED` and the advisory locks still make a second one safe.
