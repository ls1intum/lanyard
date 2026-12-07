# Research: Organizations, Projects and Maintainers (C2, part 2)

**Feature**: `specs/004-orgs-projects-maintainers`
**Date**: 2026-11-27

---

## R1 — Verifying without trusting the setup address

**Decision**: `/github/installed?installation_id=…` only starts a check. The check asks GitHub for the installation of the linked org (`GET /orgs/{org}/installation` with the App JWT) and verifies that one: account ID and type, not suspended, `repository_selection: all`, permissions.

**Rationale**: GITHUB_APP.md section 5, step 3: anyone can make up an installation ID. Asking GitHub by org makes the ID in the address irrelevant, and the same check serves the webhook and the "check again" button.

---

## R2 — One project, one GitHub resource, two teams

**Decision**: Creating a project writes the project, a `resource` row of kind `GITHUB`, its `github_resource` row, two `github_team` rows (name and expected slug, no GitHub ID yet) and the repositories, then queues `CREATE_TEAM` twice. The `TEAM_CREATED` outcome fills in the GitHub ID and the actual slug, and queues the repository roles.

**Rationale**: DESIGN.md section 7.5: a project has exactly one GitHub resource with one team per role and at least one repository. Creating everything in one transaction keeps that true from the start; the "being set up" state covers the time until GitHub is done (DD-32).

**Inheritance mapping**: joined tables (`resource` plus one table per kind). The open point of DESIGN.md section 13 ("Entity mapping") is decided here: the kinds have disjoint, mostly mandatory columns, which a single table could not declare `NOT NULL`.

---

## R3 — End dates: dates, timestamps and caps

**Decision**:

- A grant's `endsAt` is a calendar date (diagram 04a). Access ends at the end of that day in Europe/Berlin, so the membership's `endsAt` (a timestamp) is the start of the next day in Europe/Berlin, stored in UTC.
- A grant's `duration` is an ISO-8601 period (`P12M`). The membership's `endsAt` is `startsAt` plus the period in Europe/Berlin calendar terms (12 months from 14 March 10:00 is 14 March next year 10:00).
- Caps: an appointment or renewal date must be after today and at most `maxAppointment` after today (DD-30); a developer's custom end date (after the MVP) at most `maxDuration` after the request day (DD-6).
- "Today" is the date of the `Clock` in Europe/Berlin.

**Rationale**: Admins and developers think in days in Munich. One place (`EndDates`) holds the rules and is unit-tested at month ends, leap days and the change to and from summer time.

---

## R4 — Waiting additions without a cycle

**Decision**: A maintainer membership waits for two things before its addition can be queued: the person's GitHub link and the maintainers team. Two subscribers in Access queue it when the last one arrives:

- `IdentityEvents.GitHubAccountLinked` (spec 002) → additions for the person's `PROVISIONING` memberships whose team exists and that have no task yet.
- `OrganizationEvents.TeamReady(projectId, role, githubTeamId, slug)` (new, published by Organization after it stored the team) → additions for that project's `PROVISIONING` memberships of that role whose person has a GitHub link.

Both run in the publishing transaction (PROJECT_LAYOUT.md section 2).

**Rationale**: Organization and Identity never call Access (DESIGN.md section 5). Dedupe keys make a second queuing harmless.

---

## R5 — The org exit in one place

**Decision**: `MembershipLifecycle.end(...)` queues `REMOVE_FROM_ORG` when the person has no other `PROVISIONING` or `ACTIVE` membership of either role in any project whose GitHub resource is in the same org. In the MVP the cleanup mode is always automatic (GA-11). Provisioning's owner guard keeps owners (GA-12). Approving or appointing a new membership in that org cancels a pending `REMOVE_FROM_ORG` by its dedupe key.

**Rationale**: DD-34 and MEM-2: one decision point, used by removal here, by expiry in spec 006 and by revoke and offboarding later.

---

## R6 — Open for requests is computed

**Decision**: `OpenForRequests` combines `OrganizationCatalog.setupState(projectId)` (installation verified, resource ready, `acceptsRequests`) with Access's own count of active maintainer memberships. It returns the state and the missing conditions.

**Rationale**: DESIGN.md section 7.5: computed, not stored. Org admins would count as well; they come after the MVP.

---

## R7 — Which pages and which parts of them

**Decision**: The pages are moved from the mockups and reduced to the MVP:

| Mockup | Kept | Left out (after the MVP) |
|---|---|---|
| `platform-orgs.html` | org list, state, "New project", "Check again" | owners column, enforcement and cleanup mode |
| `add-org.html` | steps 1 to 3: login, tutorial and install link, check result | owners read from GitHub |
| `project-new.html` | name, description, repositories with warnings, team names, preview | takeover of existing teams, parent team |
| `members.html` | maintainers panel (appoint, renew, remove for platform admins; read-only for maintainers) | developers list, direct grants, revoke, search |
| `project-settings.html` | requests switch, setup state, repositories (platform admin) | archive, delete, check switch, Slack |
| `projects.html` | public list and search | request status per project (spec 005) |
