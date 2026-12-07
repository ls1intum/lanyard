# Feature Specification: Enforcement of Access (PRJ-6)

**Feature Branch**: `010-enforcement`

**Created**: 2026-12-07

**Status**: Draft

**Input**: MVP.md, "Was in dieser Iteration bewusst fehlt", item 3; REQUIREMENTS.md PRJ-6, PRJ-8, LEG-1, ORG-4, MEM-5; DESIGN.md DD-7, DD-8, DD-33, DD-34, sections 6.3, 6.5, 7.3, 8.3 and 9.4; GITHUB_APP.md GA-7, GA-12, GA-16, sections 4, 6 and 8. The rules below are **stricter than DESIGN.md section 9.4 and GITHUB_APP.md section 8**; see "Changes to the design".

---

## Summary

Lanyard becomes the only way to get access to the repositories of a linked org. For every linked org:

- **Unknown teams are deleted at once** (OD-1006). A team is known when it is a project's developers or maintainers team; both are top-level teams (spec 004). Every other team is deleted, including teams with no repository access and nested teams, which GitHub deletes with their parent. A team above an exempted team is kept, because deleting it would delete the exempted team (FR-013).
- **Unknown repository access is removed on every repository** of the org, not only on mapped ones.
- **Mapped repositories keep only the developers team (Write) and the maintainers team (Maintain)** of the projects they are mapped in.
- **Unmapped repositories keep no access at all** (OD-1007). Every repository that people need must belong to a project.
- This covers direct collaborators, extra permissions of single users, outside collaborators, pending repository and org invitations, and the roles of other teams. The App cannot change the org base permission (GA-7); a base permission above "none" is reported and blocks enforcing mode (OD-1001).
- **Owners are never changed** (ORG-4, GA-12). They keep access to every repository through their org role.
- **Dry run first.** Every org starts in dry run: Lanyard lists everything it would delete or remove and changes nothing. Changes happen only after an org admin switches enforcement on.
- **Exemptions.** A legacy exemption (LEG-1) keeps a named team or person, each with an end date. Switching the check off for a resource (PRJ-8) keeps that project's teams as they are. Everything else unknown is still removed. When an exemption ends, the team or access counts as unknown.
- **Every deletion and removal is written to the audit log.**

Out of scope: team takeover with a diff (PRJ-3, DD-7), the manual cleanup mode and the cleanup list (ORG-8), removing org members without a project (reported only, see FR-014), other GitHub Apps and deploy keys (not visible to the App, GITHUB_APP.md section 8).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Dry run shows what would change (Priority: P1)

An org admin opens "Access checks" for their org. Lanyard runs a check every night and after GitHub changes. In dry run, it lists every finding with the action it would take, and changes nothing.

**Why this priority**: PRJ-6. Nobody switches on automatic deletion without seeing first what it would delete.

**Independent Test**: In `sandbox-org`, create an extra team `old-team`, a direct collaborator on a mapped repo, a team with Admin on an unmapped repo, and a pending repo invitation. Run a check and compare the findings.

**Acceptance Scenarios**:

1. **Given** a newly linked org, **Then** its enforcement mode is `DRY_RUN`.
2. **Given** a run in `DRY_RUN`, **Then** every finding is recorded with the action `REPORTED` and the action it would take (`would: DELETE_TEAM`, …), and no provisioning task is queued.
3. **Given** a finding, **Then** the org admin sees its kind, the team, person or repository, the access it gives, and the planned action. Findings that delete a team or remove a collaborator, which also deletes their private fork of that repository, are listed first.
4. **Given** an org admin or a platform admin presses "Start dry run" (`POST /api/organizations/{id}/reconciliation-runs` with `dryRun: true`), **Then** a dry run starts at once, whatever the org's mode (at most one run per org at a time; `409 run_in_progress` while one runs). The page shows its progress and then its findings.
5. **Given** an org in `ENFORCING`, **When** an org admin presses "Run now" (`dryRun: false`), **Then** an enforcing run starts at once. **Given** an org in `DRY_RUN`, **Then** the button is not shown and the API answers `409 dry_run_mode`. **Given** a platform admin who is no org admin, **Then** `403`.
6. **Given** GitHub cannot be read completely for an org, **Then** the run fails for that org, records nothing as removed, and warns the platform admins.

---

### User Story 2 — An org admin switches enforcement on (Priority: P1)

**Why this priority**: PRJ-6: "every new org starts in dry-run mode until an org admin switches enforcement on."

**Acceptance Scenarios**:

1. **Given** an org admin, **When** they call `PUT /api/organizations/{id}/enforcement` with `ENFORCING` and `preview: true`, **Then** they get the counts of the latest dry run (teams to delete, people to remove, invitations to cancel) and its time.
2. **Given** no completed dry run in the last 24 hours, **Then** switching to `ENFORCING` is refused with `409 dry_run_required`.
3. **Given** the org's base permission is above "none" (a `BASE_PERMISSION` finding in the latest run), **Then** switching is refused with `409 base_permission` and a link to the GitHub setting (OD-1001).
4. **Given** a confirmed switch, **Then** the mode is stored, an audit event `ENFORCEMENT_MODE_CHANGED` (old and new value) is written, and the next run acts.
5. **Given** a platform admin who is no org admin, **Then** `403` (DD-42: platform admins change no org settings).
6. **Given** `ENFORCING`, **When** an org admin switches back to `DRY_RUN`, **Then** pending enforcement tasks that have not started are cancelled.

---

### User Story 3 — Unknown teams are deleted (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a team that is not the developers or maintainers team of any project in the org, and no exemption covers it, **When** an enforcing run finds it, **Then** `DELETE_TEAM` is queued and the finding is `UNKNOWN_TEAM` / `REMOVED`.
2. **Given** such a team with no repository access, **Then** it is deleted as well.
3. **Given** an unknown team with unknown child teams, **Then** one `DELETE_TEAM` is queued for the top team; GitHub deletes the children with it, and each child is recorded as its own `UNKNOWN_TEAM` / `REMOVED` finding.
4. **Given** a team with a pending `CREATE_TEAM` task, **Then** it is skipped in that run.
5. **Given** a team with an active legacy exemption, **Then** it is kept (`EXEMPTED`) with its members and roles.

---

### User Story 4 — Repositories keep only the project teams (Priority: P1)

**Acceptance Scenarios**:

1. **Given** a mapped repository, **Then** after an enforcing run its access consists of the developers team with Write and the maintainers team with Maintain of each project it is mapped in, plus the owners, and nothing else.
2. **Given** a direct collaborator on any repository (mapped or not), **Then** the collaborator is removed (`REMOVE_COLLABORATOR`).
3. **Given** an outside collaborator with access to any repository, **Then** they are removed from the org's repositories (`REMOVE_OUTSIDE_COLLABORATOR`).
4. **Given** a pending repository invitation, **Then** it is cancelled (`CANCEL_REPO_INVITATION`). **Given** a pending org invitation that Lanyard did not create, with the role `direct_member`, **Then** it is cancelled (`CANCEL_ORG_INVITATION`). Invitations to become owner or billing manager are reported only.
5. **Given** a project team with a role other than its fixed one on a mapped repository (for example Admin), **Then** the fixed role is set again (`TEAM_DRIFT`). **Given** a project team with access to a repository not mapped in its project, **Then** that access is removed.
6. **Given** an unmapped repository, **Then** every team and collaborator access to it is removed; only the owners keep access. The dry run lists unmapped repositories with access as their own group, so they can be mapped to a project before the switch.
7. **Given** the members of a project team differ from the expected members (DESIGN.md section 8.3), **Then** missing members are added and extra members removed (`TEAM_DRIFT`).
8. **Given** a person with a pending provisioning task, **Then** they are skipped in that run.

---

### User Story 5 — Exemptions (Priority: P1)

An org admin adds legacy exemptions for teams and people that must keep their access during the transition. They can also switch the check off for one project's resource, for example a project whose team holds a bot.

**Why this priority**: LEG-1 is a must-have: existing members are not imported, so without exemptions the first enforcing run removes them.

**Acceptance Scenarios**:

1. **Given** an org admin, **When** they add an exemption for team `artemis-legacy` until 2027-03-31 with a reason, **Then** the team, its members' access through it, and its repository roles are kept and recorded as `EXEMPTED` until that day ends.
2. **Given** an exemption for person `octo-alice` (GitHub ID), **Then** their direct and outside-collaborator access on any repository is kept and recorded as `EXEMPTED`. Their org membership is not protected (DD-34).
3. **Given** an exemption whose end date has passed, **Then** the next run treats the team or access as unknown.
4. **Given** an exemption end date more than `maxDuration` ahead, **Then** `422` (OD-1003).
5. **Given** `PUT /api/resources/{id}/reconcile` with `false`, **Then** the project's two teams are not corrected or reported (`EXEMPTED`), and all other access on the same repositories is still removed (GA-16). Lanyard still adds and removes the people whose access it grants.
6. **Given** the overview, **Then** all exemptions of the org are listed with subject, reason, creator and end date, and those ending within 14 days are highlighted (LEG-1: "all exemptions are listed in the overview").
7. **Given** an exemption is added, changed or ended, **Then** an audit event is written.

---

### User Story 6 — Every change is audited (Priority: P1)

**Acceptance Scenarios**:

1. **Given** an enforcing run queues a removal, **Then** an `AuditEvent` with actor `SYSTEM`, the finding kind, the subject, the repository and the run is written in the same transaction.
2. **Given** a run that removed something, **Then** the org admins and platform admins see a run summary with counts on the `enforcement` screen. Mails about runs come with the notifications of phase 2; a failed task is mailed as in spec 006.

---

### Edge Cases

- **Owners** have access to every repository through their role. They are reported as `ORG_OWNER` and never changed, and their direct collaborator entries are also left alone (GA-12).
- **The App's own bot** and other GitHub Apps do not appear as collaborators; they are out of reach (GITHUB_APP.md section 8).
- **A team that GitHub syncs from an identity provider**: deleting it fails with `403`. The finding becomes `FAILED` and is reported to the org admins.
- **Repositories added to the org later**: covered by the next run, since every repository is checked. A member who creates a repository becomes its admin on GitHub and loses that access in the next run unless the repository is mapped first. Org owners should switch off repository creation by members before enforcing.
- **References to deleted teams**: CODEOWNERS entries, ruleset and branch protection bypass lists, environment reviewers and org roles that name a deleted team stop working. This is accepted (OD-1006); the dry run is the place to find such teams and exempt or take them over.
- **Many findings in the first enforcing run**: the tasks are queued in lanes per installation and run at the gateway's write pace (GITHUB_APP.md section 9).
- **A finding that disappears before its task runs** (someone fixed it by hand): the task treats "already gone" as success.
- **Org webhooks during a run**: runs are debounced; a run started by a webhook waits until the current run ends.
- **An exempted team below an unknown team**: GitHub deletes child teams with their parent, so the unknown team and every team above it are kept. They are reported with no planned action. Their repository access is `EXEMPTED` too, because the exempted team gets its repository roles through them. Their other child teams and every unrelated unknown team are still deleted. Once the exemption ends, the next run deletes the unknown team with its children.

---

## Requirements *(mandatory)*

### Functional Requirements

**Modes and runs**

- **FR-001**: Every `GitHubOrg` MUST have an enforcement mode, `DRY_RUN` (default for new and existing orgs) or `ENFORCING`.
- **FR-002**: Only org admins of the org (spec 007) MUST be able to change the mode. Switching to `ENFORCING` MUST require a completed run in the last 24 hours with no `BASE_PERMISSION` finding, and MUST support `preview` (OD-1001, OD-1002).
- **FR-003**: The reconciliation job in Enforcement MUST run per org with a verified installation every night, 5 minutes after the last "GitHub changed" event for that org, and on request. At most one run per org at a time (advisory lock).
- **FR-004**: A run MUST read everything first through read-only installation tokens and decide afterwards; if any read fails, the run MUST end as `FAILED` without findings acted on.

**What is known**

- **FR-005**: Known teams are the developers and maintainers teams of the projects in the org (`github_team`).
- **FR-006**: Expected repository access: for each mapped repository, the developers team with `push` and the maintainers team with `maintain` of each project it is mapped in. No other team, collaborator or invitation is expected on any repository.
- **FR-007**: Expected team members: as DESIGN.md section 8.3 (developer memberships `PROVISIONING` with an accepted invitation or `ACTIVE` in the developers team; maintainer memberships likewise in the maintainers team).

**Findings and actions**

| Kind | Found by | Action when enforcing |
|---|---|---|
| `UNKNOWN_TEAM` | `GET /orgs/{org}/teams` | `DELETE_TEAM` (child teams go with their parent) |
| `UNMANAGED_TEAM_ACCESS` | `GET /repos/{o}/{r}/teams` | `REMOVE_TEAM_REPO` for a known team on a repository not mapped in its project |
| `TEAM_DRIFT` | team repos and members | `SET_TEAM_REPO_ROLE`, `ADD_MEMBER`, `REMOVE_MEMBER` |
| `UNMANAGED_COLLABORATOR` | `GET /repos/{o}/{r}/collaborators?affiliation=direct` | `REMOVE_COLLABORATOR` |
| `OUTSIDE_COLLABORATOR` | `GET /orgs/{org}/outside_collaborators` | `REMOVE_OUTSIDE_COLLABORATOR` (removes from every repository of the org) |
| `UNMANAGED_INVITATION` | repo invitations; org invitations not created by Lanyard | `CANCEL_REPO_INVITATION`; `CANCEL_ORG_INVITATION` for `direct_member`, report others |
| `BASE_PERMISSION` | `affiliation=all` minus teams, direct and owners | report; blocks `ENFORCING` (OD-1001) |
| `ORG_OWNER` | `GET /orgs/{org}/members?role=admin` | report only |
| `ORG_MEMBER_WITHOUT_PROJECT` | `GET /orgs/{org}/members` | report only in this spec |

- **FR-008**: Each finding MUST be recorded with run, kind, subject (team or user, GitHub ID and name), repository where it concerns one, the access found, the planned action and the action taken (`REMOVED`, `ADDED`, `REPORTED`, `EXEMPTED`, `FAILED`).
- **FR-009**: In `ENFORCING`, each action MUST be queued as a `ProvisioningTask` and audited in the same transaction. In `DRY_RUN` or a run with `dryRun: true`, nothing is queued.
- **FR-010**: Subjects with a pending provisioning task MUST be skipped in that run.
- **FR-011**: Owners MUST never be changed, invited, removed or have their collaborator entries removed (GA-12).
- **FR-012**: Project teams have no parent (spec 004). If a known team has a parent team on GitHub, the run MUST end as `FAILED` without acting, because deleting that parent would delete the project team.

**Exemptions**

- **FR-013**: `LegacyExemption` names a team (GitHub team ID and slug) or a person (GitHub user ID and login), has an end date (end of that day, Europe/Berlin) at most `maxDuration` ahead, a reason and its creator. While active, findings about that team (the team itself, its members and its repository roles) or that person's direct and outside-collaborator access are `EXEMPTED`. It does not keep a person in the org (DD-34). An exempted team also keeps the teams above it, which GitHub would otherwise delete it with.
- **FR-014**: `ORG_MEMBER_WITHOUT_PROJECT` is reported only; removal and the cleanup modes come with ORG-8.
- **FR-015**: `GitHubResource.reconcile` (default `true`) MUST, when `false`, make the run skip correcting that project's teams and record findings about them as `EXEMPTED` (GA-16). Only org admins switch it.

**API and client**

- **FR-016**: The API of DESIGN.md sections 6.3 and 6.5 for this area MUST exist: `PUT /api/organizations/{id}/enforcement`, `GET`/`POST /api/organizations/{id}/reconciliation-runs`, `GET /api/reconciliation-runs/{id}/findings`, `GET`/`POST /api/organizations/{id}/legacy-exemptions`, `PUT`/`DELETE /api/legacy-exemptions/{id}` (end early or change the date), `PUT /api/resources/{id}/reconcile`. Org admins act. Platform admins read, and may start dry runs.
- **FR-017**: The web client MUST show the `enforcement` screen for org admins: mode with the switch and preview, a "Start dry run" button, a "Run now" button in `ENFORCING` mode, latest runs with progress, findings grouped by action, exemptions with add and end. Platform admins see it with "Start dry run" as the only action.

**GitHub App**

- **FR-018**: The reads use a token with Members (read), Administration (read) and Metadata (read) on all repositories; removals use Members (write) and Administration (write) on the repositories being fixed (GITHUB_APP.md section 4). No new permission is requested (OD-1001).

### Key Entities

- **GitHubOrg** gets `enforcement_mode`.
- **GitHubResource** gets `reconcile`.
- **LegacyExemption** (new, Organization Management).
- **ReconciliationRun** and **ReconciliationFinding** (new, Enforcement).
- **ProvisioningTask** gets the types `DELETE_TEAM`, `REMOVE_COLLABORATOR`, `REMOVE_OUTSIDE_COLLABORATOR`, `CANCEL_REPO_INVITATION`, `CANCEL_ORG_INVITATION`.

---

## Success Criteria *(mandatory)*

- **SC-001**: In tests, a run in `DRY_RUN` never queues a task or calls a GitHub write endpoint.
- **SC-002**: After one enforcing run on the sandbox org, a fresh dry run reports nothing except owners, exemptions and `ORG_MEMBER_WITHOUT_PROJECT`.
- **SC-003**: No test or staging run ever removes or changes an owner, or deletes a team that has a project team below it.
- **SC-004**: A check of an org with 300 repositories finishes within 10 minutes and uses less than half of the installation's hourly rate limit.
- **SC-005**: Every removal has an audit event that names the run, the finding and the subject.

---

## Changes to the design

Write these back into DESIGN.md and GITHUB_APP.md when the spec is accepted.

| Change | Before | Where |
|---|---|---|
| Unknown teams are **deleted**, also without repository access | the team's access to mapped repositories was removed (`UNMANAGED_TEAM`) | DESIGN.md 9.4, GITHUB_APP.md 6 and 8 |
| Checks cover **every repository**, unmapped ones lose all access | only mapped repositories were checked | DESIGN.md 9.4, GITHUB_APP.md 8, PRJ-6 wording |
| Outside collaborators are removed from the org's repositories | only from mapped repositories | GITHUB_APP.md 6 |
| Org invitations not created by Lanyard are cancelled (`direct_member`) | reported only | DESIGN.md 9.4 |
| Base permission above "none" blocks `ENFORCING` | reported only | DD-8, GA-7 stays |
| Project teams are top level, no parent team | optional parent team | DESIGN.md, wherever the parent team of a resource appears |
| New task types and `FindingKind` values (`UNKNOWN_TEAM`, `UNMANAGED_TEAM_ACCESS`) | `UNMANAGED_TEAM` | DESIGN.md 7.4 |
| An exemption's end date is capped at `maxDuration` | no cap | LEG-1, DD-7 |

---

## Constraints

- **Owners are never changed** (GA-12).
- **Lanyard never changes org-wide settings** (GA-7).
- **Read everything, then act**: a partial read never leads to removals.
- **All writes through the outbox** (DD-5).

---

## Open Decisions

- **OD-1001 — Base permission.** *Decided 2026-12-07: the default.* The App cannot change it without Organization administration (write), which GA-7 rules out. Default: report it, and refuse `ENFORCING` while it is above "none"; the org owner changes it on GitHub. Alternative: ask for the extra permission.
- **OD-1002 — A safety limit on enforcing runs.** *Decided 2026-12-07:* no limit beyond the required dry run of the last 24 hours and the preview; every enforcing run acts. Accepted risk: wrong data in Lanyard's own database (a bad migration, a restore, an org linked again) makes project teams unknown, and the next run deletes them. Rejected: holding a run that would delete more than N teams until an org admin confirms.
- **OD-1003 — Longest exemption.** *Decided 2026-12-07: the default.* Default: `maxDuration` (12 months). Alternative: no limit.
- **OD-1004 — Notice before an exemption ends.** *Decided 2026-12-07: the default.* Default: highlighted in the overview 14 days before; mails come in phase 2.
- **OD-1005 — Existing teams.** *Decided 2026-12-07:* existing teams need no takeover or exemption before the org is linked. In `DRY_RUN` they are only listed with the action that enforcing would take (`would: DELETE_TEAM`, `would: REMOVE_COLLABORATOR`, …). They are deleted, and people removed, only after an org admin switches the org to `ENFORCING`. Exemptions (LEG-1) and team takeover (PRJ-3) stay available for teams that must survive the switch.
- **OD-1006 — Unknown teams.** *Decided 2026-12-07:* deleted at once in the first enforcing run, including teams with no repository access. Rejected: removing their roles first and deleting them after a grace period, or never deleting them.
- **OD-1007 — Unmapped repositories.** *Decided 2026-12-07:* they keep no access; every repository that people need must belong to a project. The dry run lists them as their own group. Rejected: reporting only, or sparing newly created repositories for some days.

---

## Assumptions

- Spec 007 is done (org admins exist). Specs 008 and 009 are not required.
- GITHUB_APP.md section 13, items 1 and 2 are confirmed on the staging App before this spec is built.
