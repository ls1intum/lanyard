# Quickstart: GitHub Provisioning (C2, part 1)

**Feature**: `specs/003-github-provisioning`

A validation guide. Scenarios 1 to 5 run against the GitHub stubs; scenario 6 needs the staging App and the sandbox org. Because this spec has no screens, tasks are queued from an integration test or, in the `e2e` profile only, from a test helper.

---

## Prerequisites

```bash
docker compose -f deploy/compose.test.yaml up --build
cd server && ./gradlew integrationTest --tests '*provisioning*'
```

Stub data: org `sandbox-org` (ID 11111, installation 22222), team `demo-developers` (ID 33333), user `octo-student1` (ID 1001, not in the org), user `octo-member` (ID 1003, active org member), user `octo-owner` (ID 1004, org owner).

---

## Scenario 1 — Add a member (US1)

1. Queue `ADD_MEMBER` for `octo-member`. **Expect**: `PUT /orgs/sandbox-org/teams/demo-developers/memberships/octo-member` with `role: member`; task `DONE`, outcome `ADDED`; one `TaskOutcome` event.
2. Queue `ADD_MEMBER` for `octo-student1`. **Expect**: `POST /orgs/sandbox-org/invitations` with `invitee_id: 1001`, `role: direct_member`, `team_ids: [33333]`; `github_invitation_id` stored; outcome `INVITED`.
3. Queue the same `ADD_MEMBER` again while the first is pending. **Expect**: the same task ID; one row.

## Scenario 2 — Retries and order (US1, US5)

1. Let the stub answer `502` three times, then `200`. **Expect**: `attempts = 3`, gaps of about 1, 2 and 4 minutes (move the clock), then `DONE`.
2. Let the stub answer `429` with `retry-after: 120`. **Expect**: `next_attempt_at` 2 minutes later, `attempts` unchanged.
3. Queue `ADD_MEMBER` (failing with `502`) and then `REMOVE_FROM_ORG` for the same person. **Expect**: the removal does not run while the addition is pending.
4. Let the stub always answer `502`. **Expect**: after 6 attempts, `FAILED`, `failure_kind = RETRIES_EXHAUSTED`, one `TaskFailed` event.
5. Let the invitation answer `422` "invitee not found". **Expect**: `FAILED` at once with `USER_GONE`.

## Scenario 3 — Removals and the owner guard (US1)

1. Queue `REMOVE_MEMBER` for a person not in the team. **Expect**: `DONE`, outcome `ALREADY_DONE`.
2. Queue `REMOVE_FROM_ORG` for `octo-owner`. **Expect**: one `GET /orgs/sandbox-org/memberships/octo-owner`, no `DELETE`; outcome `SKIPPED_OWNER`.

## Scenario 4 — Joined and failed invitations (US2)

1. With the `INVITED` task of scenario 1.2, switch the stub's team membership for `octo-student1` to `active` and send a signed `organization` `member_added` webhook. **Expect**: within a minute, outcome `JOINED` with `outcome_at`; `outcome_applied_at` empty until a subscriber marks it.
2. Repeat without the webhook and move the clock 15 minutes. **Expect**: the watcher records `JOINED`.
3. Put the invitation ID into the stub's `failed_invitations`. **Expect**: outcome `INVITATION_FAILED`.
4. Call `unappliedOutcomes()`. **Expect**: the outcomes of steps 1 to 3 until `markApplied` is called for them.

## Scenario 5 — Webhooks and tokens (US3, US4)

1. Send a delivery with a wrong signature. **Expect**: `401`; no row in `webhook_delivery`.
2. Send a valid delivery twice with the same `X-GitHub-Delivery`. **Expect**: `202`, then `200`; processed once.
3. Send `organization` `member_added` for an unknown installation. **Expect**: logged and dropped.
4. Inspect the WireMock journal for `POST /app/installations/22222/access_tokens`. **Expect**: membership tasks ask for `{"members":"write"}` only; `SET_TEAM_REPO_ROLE` asks for `members` and `administration` write with one `repository_ids` entry.
5. Search the server log and a database dump for `ghs_` and `-----BEGIN`. **Expect**: no match.

## Scenario 6 — Staging App (SC-007)

1. With staging credentials, run `./gradlew integrationTest -Pstaging --tests '*StagingAppCheckIT*'` against the sandbox org. **Expect**: the nine checks of GITHUB_APP.md section 13 pass or record their answer.
2. Create a team, invite a real test account, accept the invitation on GitHub. **Expect**: `JOINED` within a minute via the webhook.
3. Write the answers into GITHUB_APP.md section 13 and record new WireMock mappings.
