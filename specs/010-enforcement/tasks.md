# Tasks: Enforcement of Access (PRJ-6)

**Input**: [spec.md](spec.md) · [plan.md](plan.md) · [data-model.md](data-model.md) · [quickstart.md](quickstart.md); specs 001 to 007 done.

**Format**: `[ID] [P?] [Story?] Description with file path`

---

## Phase 1: Setup

- [ ] T001 Confirm GITHUB_APP.md section 13, items 1, 2 and 8 on the staging App; confirm that `DELETE /orgs/{org}/teams/{slug}` deletes child teams and that `DELETE /orgs/{org}/outside_collaborators/{user}` works with Members (write)
- [x] T002 Decide OD-1001 to OD-1005 with the owner

## Phase 2: Foundational

- [x] T003 Migration `015_enforcement.xml` (skill: add-migration)
- [x] T004 [P] `GitHubSnapshot` with all reads, pagination and the read-only token; stub recordings of a full sandbox org
- [x] T005 [P] The five new task types in `GitHubTeams.java`, each idempotent and with the owner guard
- [x] T006 [P] `OrganizationCatalog`: known teams, mapping, mode, exemptions, reconcile flags
- [x] T007 [P] `AccessWorkflow.expectedTeamMembers(org)`
- [x] T008 `Comparison` with table-driven unit tests for every row of the findings table, owners, exemptions, pending tasks and child teams

## Phase 3: US1 — Dry run

- [x] T009 [US1] `ReconciliationJob`: nightly, debounced after "GitHub changed", manual; advisory lock per org; runs and findings stored
- [x] T010 [US1] Test: a dry run calls no non-GET endpoint and queues nothing (SC-001)
- [x] T011 [US1] `GET`/`POST …/reconciliation-runs`, `GET …/findings`; permission tests: dry run by O and P, live run by O only and only in `ENFORCING`
- [x] T012 [US1] Failed read → `FAILED` run, alert to platform admins

## Phase 4: US2 — Switching on

- [x] T013 [US2] `PUT …/enforcement` with preview, `409 dry_run_required`, `409 base_permission`, audit; back to `DRY_RUN` cancels pending `enf:` tasks

## Phase 5: US3, US4, US6 — Acting

- [x] T014 [US3] [US4] `FindingActions`: queue tasks with `dedupeKey` and audit in one transaction
- [x] T015 [US3] Integration test: unknown team deleted together with its unknown child team; a known team with a parent fails the run
- [x] T016 [US4] Integration test: mapped repo ends with exactly the two project teams; unmapped repo ends empty; owners untouched (SC-002, SC-003)
- [x] T017 [US6] Run summary for org admins and platform admins

## Phase 6: US5 — Exemptions

- [x] T018 [US5] Legacy exemption endpoints with the cap and audit
- [x] T019 [US5] `PUT /api/resources/{id}/reconcile`
- [x] T020 [US5] Tests: exempted team kept; ended exemption treated as unknown; exempted person kept on repos but not in the org

## Phase 7: Web client

- [x] T021 `./gradlew updateApi`; regenerate the web client
- [x] T022 `EnforcementPage.tsx` and `ExemptionDialog.tsx` (skill: add-page); "Start dry run" for O and P, "Run now" for O in `ENFORCING`; run progress; axe check (axe check still open)

## Phase 8: Polish

- [ ] T023 Load test with a 300-repository snapshot (SC-004)
- [x] T024 [P] Update DESIGN.md, GITHUB_APP.md and the org owner checklist (section 11) in Outline with "Changes to the design"
- [x] T025 [P] Update the org admin guide in `docs/`
- [ ] T026 Run [quickstart.md](quickstart.md) on the staging App
