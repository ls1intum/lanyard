# Quickstart: Organizations, Projects and Maintainers (C2, part 2)

**Feature**: `specs/004-orgs-projects-maintainers`

A validation guide. Scenarios 1 to 5 run on `deploy/compose.test.yaml` with the GitHub stubs; scenario 6 repeats the main path on the staging App and the sandbox org.

---

## Prerequisites

Specs 001 to 003 done. Test realm users `admin1` (platform admin), `student1` (linked to GitHub 1001), `student2` (signed in, not linked). Stubs: org `sandbox-org` (ID 11111) with installation 22222 on all repositories, repositories `sandbox-org/alpha` (ID 501) and `sandbox-org/beta` (ID 502), existing team `legacy-team`.

---

## Scenario 1 — Link the org (US1)

1. As `admin1`, open "Organizations" → "Add organization", enter `sandbox-org`. **Expect**: state "waiting for installation", the install link and the owner tutorial.
2. Open `/github/installed?installation_id=99999&setup_action=install`. **Expect**: redirect to `/installed` ("Installation received…"); Lanyard asked the stub `GET /orgs/sandbox-org/installation`, not installation 99999.
3. **Expect**: state `READY`; `known_installation` has 22222; audit `INSTALLATION_VERIFIED`.
4. Switch the stub to `repository_selection: selected` and click "Check again". **Expect**: state `PROBLEM`, problem `NOT_ALL_REPOSITORIES`, explained on the page.
5. Send a signed `installation` `suspended` webhook. **Expect**: `PROBLEM` (`SUSPENDED`); the installation is paused in `known_installation`. Unsuspend and check again: `READY`.
6. As `student1`, `POST /api/organizations`. **Expect**: `403`. As `admin1`, link `sandbox-org` again: `409`.

## Scenario 2 — Create a project (US2)

1. As `admin1`, "New project" in `sandbox-org`: name "Demo", both repositories. **Expect**: the repository list comes from `GET /api/organizations/{id}/repositories`.
2. Preview with team name `legacy-team`. **Expect**: refusal "the team legacy-team already exists".
   Create teams `demo-developers` and `demo-maintainers` on GitHub and preview with the defaults. **Expect**: one refusal naming both teams. Delete both teams on GitHub before step 3.
3. Preview with the defaults. **Expect**: teams `demo-developers` (push) and `demo-maintainers` (maintain); no warnings.
4. Confirm. **Expect**: the project in state `BEING_SET_UP`; two `CREATE_TEAM` tasks; after they finish, four `SET_TEAM_REPO_ROLE` tasks (`push` and `maintain` on both repositories); then `READY`.
5. Create a second project "Demo 2" with `sandbox-org/alpha`. **Expect**: preview warning "sandbox-org/alpha is mapped in Demo".
6. In "Demo", remove `beta` with preview. **Expect**: `peopleLosingAccess` equals the active and provisioning members; after confirming, two `REMOVE_TEAM_REPO` tasks.

## Scenario 3 — Maintainers (US3)

1. As `admin1`, appoint `student1` to "Demo" until a date 6 months ahead. **Expect**: a maintainer membership `PROVISIONING`; an `ADD_MEMBER` task for `demo-maintainers` with GitHub ID 1001; audit `MAINTAINER_APPOINTED`.
2. Let the stub report the team membership `active` (or send `member_added`). **Expect**: membership `ACTIVE`, `starts_at` set, `ends_at` at the start of the day after the chosen date (Europe/Berlin).
3. Appoint TUM ID `zz99zzz` (unknown). **Expect**: a placeholder user; `waitingFor: SIGN_IN_AND_GITHUB_LINK`; no task.
4. Sign in as the test user with that TUM ID and link GitHub. **Expect**: the placeholder is claimed and an `ADD_MEMBER` task is queued.
5. Appoint with an end date 13 months ahead. **Expect**: `422 end_date_out_of_range`.
6. Appoint `admin1` as maintainer of "Demo", then as `admin1` renew that appointment. **Expect**: `403 own_appointment`.
7. As `student1` (now a maintainer), call `POST /api/projects/{id}/maintainers`. **Expect**: `403`.
8. Remove `student1`. **Expect**: membership `ENDED`, `REVOKED`; `REMOVE_MEMBER` and, because `student1` has nothing else in the org, `REMOVE_FROM_ORG`.

## Scenario 4 — Public lists (US4)

1. Signed out, open `/projects`. **Expect**: `sandbox-org` with "Demo", its description and maintainer names; "open for requests" yes or no; no installation details.
2. Search "demo 2". **Expect**: only "Demo 2".

## Scenario 5 — Open for requests (US5)

1. "Demo 2" has no maintainer. **Expect**: not open; as `admin1` the reasons show `NO_MAINTAINER`.
2. Appoint a maintainer to "Demo 2"; once active, as that maintainer switch requests off. **Expect**: not open, `REQUESTS_SWITCHED_OFF`; audit `REQUESTS_SWITCHED` with old and new value.

## Scenario 6 — Staging

1. Repeat scenarios 1 to 3 against the staging App and the sandbox org with a real test account. **Expect**: the teams exist on GitHub with the right roles; the invited test account gets GitHub's invitation mail and, after accepting, the membership is active within a minute.

## Scenario 7 — Accessibility

1. `pnpm test:e2e`. **Expect**: zero axe violations on every page of FR-029 in light mode, dark mode and at 390 px.
