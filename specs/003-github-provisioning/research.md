# Research: GitHub Provisioning (C2, part 1)

**Feature**: `specs/003-github-provisioning`
**Date**: 2026-11-27

---

## R1 — An outbox in the same database

**Decision**: `provisioning_task` rows are written by `ProvisioningCommands.queue(...)` inside the caller's transaction. A worker in the same process polls them.

**Rationale**: DD-5. A decision and its GitHub change commit together or not at all; a request is saved even when GitHub is down; failures are visible rows. No message broker is needed on one VM (TEC-5, TEC-6).

**Alternatives considered**: calling GitHub inside the request (lost on failure, slow); a message broker (one more container and nothing gained at this scale).

---

## R2 — Picking due tasks: `SKIP LOCKED` and lanes

**Decision**: Each task has a `lane`: `org:<githubOrgId>:user:<githubUserId>` for tasks about a person, `org:<githubOrgId>:resource:<resourceId>` for team setup. The worker selects

```sql
SELECT * FROM provisioning_task t
WHERE t.status = 'PENDING' AND t.next_attempt_at <= now()
  AND NOT EXISTS (SELECT 1 FROM provisioning_task o
                  WHERE o.lane = t.lane AND o.status = 'PENDING' AND o.created_at < t.created_at)
ORDER BY t.next_attempt_at
LIMIT 10
FOR UPDATE SKIP LOCKED;
```

**Rationale**: An `ADD_MEMBER` that is retrying must finish before a later `REMOVE_MEMBER` or `REMOVE_FROM_ORG` for the same person in the same org runs; otherwise a revoked person could be added back. Lanes give this order with one column. `SKIP LOCKED` keeps a second instance safe.

---

## R3 — Dedupe keys

**Decision**:

| Type | Dedupe key |
|---|---|
| `ADD_MEMBER`, `REMOVE_MEMBER` | `<type>:<resourceId>:<role>:<githubUserId>` |
| `REMOVE_FROM_ORG` | `REMOVE_FROM_ORG:<githubOrgId>:<githubUserId>` |
| `CREATE_TEAM` | `CREATE_TEAM:<resourceId>:<role>` |
| `SET_TEAM_REPO_ROLE`, `REMOVE_TEAM_REPO` | `<type>:<resourceId>:<role>:<githubRepoId>` |
| `CANCEL_INVITATION` | `CANCEL_INVITATION:<invitationId>` |

A partial unique index on `dedupe_key` where `status = 'PENDING'` enforces it. Spec 005 cancels a pending `REMOVE_FROM_ORG` by its key when it approves a new membership in the same org.

---

## R4 — Error classification

**Decision**:

| GitHub answer | Class | Effect |
|---|---|---|
| network error, `5xx` | transient | retry with backoff, counts as an attempt |
| `403` or `429` with rate-limit headers | rate limit | wait as GitHub says, no attempt counted |
| `422` "invitation limit" | quota | wait until the next day, no attempt counted |
| `404` or `422` for the invitee or user on add | `USER_GONE` | `FAILED` at once |
| `404` for the team | `TEAM_MISSING` | `FAILED` at once |
| `404` on a removal or cancellation | already gone | `DONE`, outcome `ALREADY_DONE` |
| installation unusable (`401` with a valid JWT, or paused) | paused | wait, no attempt counted |
| anything else `4xx` | permanent | `FAILED` at once with the message |

**Rationale**: GITHUB_APP.md sections 9 and 12. Retrying what cannot succeed only delays the report.

---

## R5 — Tokens per task

**Decision**:

| Token kind | Permissions | Repositories | Cached |
|---|---|---|---|
| `MEMBERSHIP` | `members: write` | none | yes, per installation |
| `TEAM_SETUP` | `members: write`, `administration: write` | the task's repositories | no |
| `READ` (spec 004 reads) | `members: read`, `administration: read`, `metadata: read` | none or all | yes |

The App JWT is used for `GET /app/installations/{id}` and for creating tokens.

**Rationale**: GA-5 and DD-20; GITHUB_APP.md section 4.

---

## R6 — Knowing when a person joined

**Decision**: An invited person is followed on two paths. The `organization` webhook `member_added` wakes the watcher for that org at once; the watcher also runs every 15 minutes. For each `INVITED` task it reads `GET /orgs/{org}/teams/{slug}/memberships/{login}`; `state: active` means joined. Once per org per run it reads `GET /orgs/{org}/failed_invitations` and matches the stored invitation IDs.

**Rationale**: "member added" fires when an invitation is accepted (GITHUB_APP.md section 3), but webhooks can be lost (DD-14). Accepting an invitation with `team_ids` puts the person into the team, so the team membership state is the one fact that matters.

**Alternatives considered**: reading the org membership instead of the team membership (a person could be in the org through another project and not yet in this team).

---

## R7 — Outcomes that survive a crash

**Decision**: The worker stores the outcome and its time on the task in the same transaction as the status change, then publishes an event after commit. The subscriber in Access applies it and calls `markApplied(taskId)`. A catch-up job in Access (spec 004) asks `unappliedOutcomes()` every few minutes.

**Rationale**: PROJECT_LAYOUT.md section 2: an event can be lost in a restart, so nothing may depend on delivery.

---

## R8 — Webhook intake

**Decision**: The controller reads the raw body, checks the HMAC with a constant-time comparison, inserts the delivery (primary key `X-GitHub-Delivery`, so a repeat is a no-op), and returns `202`. A processor picks unprocessed deliveries and dispatches them.

**Rationale**: GitHub's 10-second limit and redeliveries (GITHUB_APP.md section 7).

---

## R9 — Owner guard without reading owners

**Decision**: In the MVP Lanyard does not read the org owners (org admins come after the MVP). `REMOVE_FROM_ORG` therefore reads `GET /orgs/{org}/memberships/{login}` first and skips the removal if `role` is `admin`.

**Rationale**: GA-12: Lanyard never removes an owner. One extra read per org exit is cheap.
