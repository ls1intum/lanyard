# Implementation Plan: Enforcement of Access (PRJ-6)

**Branch**: `010-enforcement` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

---

## Summary

The Enforcement module gets the reconciliation job: read the org's state from GitHub through `ProvisioningCommands`, build the expected state from `OrganizationCatalog` and `AccessWorkflow`, compare, record findings, and in `ENFORCING` queue the fixes through the outbox. Organization Management gets the enforcement mode, the check switch per resource and the legacy exemptions. Provisioning gets the read calls and five new task types.

---

## Technical Context

**Language/Version**: Java 25, React 19

**Storage**: new tables `legacy_exemption`, `reconciliation_run`, `reconciliation_finding`; new columns `github_org.enforcement_mode`, `github_resource.reconcile`

**Testing**: a pure `Comparison` class with table-driven unit tests (one case per finding kind, exemptions, owners, pending tasks, child teams); integration tests against the GitHub stub with a whole org snapshot; a test that fails if a dry run calls any non-GET endpoint; staging run on `sandbox-org`

**Constraints**: read-only token for the read phase; at most 4 concurrent reads per installation (GITHUB_APP.md section 9)

---

## Constitution Check

- Enforcement uses `OrganizationCatalog`, `AccessWorkflow`, `UserDirectory`, `ProvisioningCommands`, `AuditLog`, `Notifier` only (DESIGN.md section 5) ✅
- All GitHub writes are `ProvisioningTask`s (DD-5) ✅
- Org settings changed only by org admins via `PermissionCheck` ✅
- No new App permission (GA-4, GA-7) ✅

---

## Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── provisioning/
│   ├── ProvisioningCommands.java               MODIFY  snapshot(installation, org) read; new task types
│   └── internal/github/
│       ├── GitHubSnapshot.java                 NEW     teams, team members/repos, repos, collaborators (direct, all),
│       │                                               repo and org invitations, outside collaborators, members, owners
│       └── GitHubTeams.java                    MODIFY  DELETE_TEAM, REMOVE_COLLABORATOR, REMOVE_OUTSIDE_COLLABORATOR,
│                                                       CANCEL_REPO_INVITATION, CANCEL_ORG_INVITATION; owner guard on each
├── organization/
│   ├── OrganizationCatalog.java                MODIFY  expected teams and mapping per org; mode; exemptions; reconcile flags
│   └── internal/
│       ├── LegacyExemption.java                NEW
│       ├── LegacyExemptionRepository.java      NEW
│       └── EnforcementSettings.java            NEW     mode and resource switch with audit
├── access/AccessWorkflow.java                  MODIFY  expectedTeamMembers(org)
├── enforcement/
│   ├── ReconciliationTrigger.java              MODIFY  startRun(org, dryRun)
│   └── internal/
│       ├── ReconciliationJob.java              NEW     nightly, debounced after events, on request
│       ├── Comparison.java                     NEW     pure: snapshot + expected + exemptions → findings
│       ├── ReconciliationRun.java              NEW
│       ├── ReconciliationFinding.java          NEW
│       └── FindingActions.java                 NEW     finding → TaskRequest + AuditEvent
├── access/internal/PermissionService.java      MODIFY  requireOrgAdmin(caller, org)
└── webapi/internal/EnforcementController.java  NEW

server/src/main/resources/db/changelog/changes/015_enforcement.xml   NEW

client/src/features/enforcement/
├── EnforcementPage.tsx                         NEW     mode, runs, findings, exemptions (mockup `enforcement`)
└── ExemptionDialog.tsx                         NEW
```

---

## Decisions

- **Snapshot first.** `GitHubSnapshot` reads the whole org into memory (300 repositories ≈ 1,500 calls). If any call fails, the run is `FAILED`. The comparison never sees a partial picture.
- **Owner guard twice.** `Comparison` drops owners; each removal task also reads the person's org role before acting, as `REMOVE_FROM_ORG` already does.
- **Child teams.** Project teams are top level (spec 004), so a known team never sits below an unknown one. The snapshot keeps each team's `parent.id` to record an unknown child as its own finding when its parent is deleted, and to stop with `FAILED` if a known team has a parent (FR-012).
- **Dedupe.** Each action has a `dedupeKey` (`enf:{kind}:{repo}:{subject}`), so a run while the previous run's tasks are pending queues nothing twice.
- **Exemption check** is in `Comparison` only, so tasks need no knowledge of exemptions.
- **Mode change back to `DRY_RUN`** cancels pending enforcement tasks by their `enf:` key prefix.

---

## API

| Method | Path | Who |
|---|---|---|
| PUT | `/api/organizations/{id}/enforcement` | O (`mode`, `preview`) |
| GET | `/api/organizations/{id}/reconciliation-runs` | O, P |
| POST | `/api/organizations/{id}/reconciliation-runs` | `dryRun: true`: O, P; `dryRun: false`: O, only in `ENFORCING` (`409 dry_run_mode` otherwise) |
| GET | `/api/reconciliation-runs/{id}/findings` | O, P (filter `kind`, `action`) |
| GET | `/api/organizations/{id}/legacy-exemptions` | O, P |
| POST | `/api/organizations/{id}/legacy-exemptions` | O (`subjectType`, `githubId`, `name`, `endsOn`, `reason`) |
| PUT, DELETE | `/api/legacy-exemptions/{id}` | O |
| PUT | `/api/resources/{id}/reconcile` | O (`enabled`) |
