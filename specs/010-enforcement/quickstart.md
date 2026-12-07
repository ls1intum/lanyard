# Quickstart: Enforcement of Access (PRJ-6)

**Feature**: `specs/010-enforcement`

Run on the staging App against `sandbox-org` only.

## Prerequisites

`sandbox-org` is `READY`, base permission "No permission", with project "Demo" (top-level teams `demo-developers` and `demo-maintainers`, repo `demo-app` mapped) and `student1` active in "Demo". `owner1` is org admin. Prepare by hand on GitHub:

- team `old-team` with Write on `demo-app`
- team `empty-team` with no repository access
- team `old-child` under `old-team`, with no repository access
- team `legacy-artemis` with Admin on the unmapped repo `scratch`
- `octo-bob` as direct collaborator with Admin on `demo-app`
- `octo-carol` as outside collaborator on `scratch`
- a pending repository invitation to `scratch`
- `demo-developers` changed to Admin on `demo-app`

## Scenario 1 — Dry run (US1)

1. As `owner1`, start a dry run. **Expect**: findings `UNKNOWN_TEAM` for `old-team`, `old-child`, `empty-team`, `legacy-artemis`; the unmapped repo `scratch` listed under unmapped repositories; `UNMANAGED_COLLABORATOR` `octo-bob`; `OUTSIDE_COLLABORATOR` `octo-carol`; `UNMANAGED_INVITATION`; `TEAM_DRIFT` for `demo-developers`; `ORG_OWNER` for `octo-owner1`. All `REPORTED`. Nothing changed on GitHub.

## Scenario 2 — Exemption (US5)

1. Add a team exemption for `legacy-artemis` until the end of next month.
2. Run a dry run. **Expect**: `legacy-artemis` is `EXEMPTED`.

## Scenario 3 — Switch on and act (US2, US3, US4, US6)

1. On GitHub, set the base permission to Read. Run a dry run. Try to switch to `ENFORCING`. **Expect**: `409 base_permission`. Set it back to "No permission" and run a dry run again.
2. Switch with preview, then confirm. **Expect**: audit `ENFORCEMENT_MODE_CHANGED`.
3. Start a run. **Expect**: `old-team` (with `old-child`) and `empty-team` deleted; `octo-bob` removed from `demo-app`; `octo-carol` removed; invitation cancelled; `demo-developers` back to Write; `legacy-artemis` untouched; one audit event per change.
4. Run a dry run. **Expect**: only `ORG_OWNER`, the exempted team, and `ORG_MEMBER_WITHOUT_PROJECT` for org members such as `octo-bob` who hold no membership (reported only).

## Scenario 4 — Exemption ends (US5)

1. Move the clock past the exemption's end date and run. **Expect**: `legacy-artemis` deleted.
