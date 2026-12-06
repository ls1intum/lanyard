# Feature Specification: Organizations, Projects and Maintainers (C2, part 2)

**Feature Branch**: `004-orgs-projects-maintainers`

**Created**: 2026-11-27

**Status**: Draft

**Input**: MVP.md, "Einrichtung durch Plattform-Admins" and building block C2; REQUIREMENTS.md ORG-1 to ORG-3, ORG-6, ORG-7, PRJ-1 to PRJ-5, PRJ-10, REQ-1 (open for requests), MEM-1, MEM-2; DESIGN.md DD-3, DD-7, DD-13, DD-22, DD-30, DD-32, DD-42, sections 6.3, 7, 8.5 and 9.3; GITHUB_APP.md sections 5, 6 and 11.

---

## Summary

Without setup there is nothing to request. A platform admin links a GitHub org; its owner installs the Lanyard GitHub App by following a tutorial, and Lanyard verifies the installation. The platform admin then creates a project in that org: name, description, the repositories, and the two teams, which Lanyard creates on GitHub with their fixed roles (developers: Write, maintainers: Maintain), optionally under a parent team. Last, the platform admin appoints the project's maintainers by TUM ID, each with an end date at most 12 months ahead; Lanyard adds them to the maintainers team once they have linked GitHub. Everyone, also without signing in, sees the orgs and projects and whether a project is open for requests.

This spec also sets up the membership lifecycle that spec 005 reuses: a membership becomes active when the person is in the team of their role on GitHub, and ends (with the removal from the team and, if no longer needed, from the org) when it is removed or, from spec 006 on, when it expires.

Out of scope (MVP.md, "Was in dieser Iteration bewusst fehlt"): org admins read from GitHub and their appointments, taking over existing teams with a diff, legacy teams, enforcement settings (the MVP deletes no team and removes no access it did not create; see [enforcement](../README.md#after-the-mvp-enforcement-prj-6)), archiving and deleting projects, project Slack channels.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Link a GitHub org and verify the App installation (Priority: P1)

A platform admin enters the login of an AET GitHub org. Lanyard shows the installation link and a step-by-step tutorial written for the GitHub org owner. The owner installs the App on all repositories. Lanyard checks the installation and, once it passes, the org can be used.

**Why this priority**: ORG-2, ORG-3, ORG-6. Every project lives in a verified org.

**Independent Test**: Link `sandbox-org`, install the staging App on it, and watch the org become usable; then install it on selected repositories only and watch the check fail with a clear reason.

**Acceptance Scenarios**:

1. **Given** a platform admin, **When** they enter `sandbox-org`, **Then** Lanyard resolves its numeric ID, stores the org as "waiting for installation" and shows the installation link and the tutorial (the checklist of GITHUB_APP.md section 11).
2. **Given** the owner installed the App on all repositories with all permissions, **When** GitHub sends them to Lanyard's setup address, **Then** they see "Installation received. Lanyard is checking it." The signed installation webhook triggers verification and the org becomes usable once Lanyard registers the installation for provisioning.
3. **Given** the owner installed it on selected repositories only, **When** the check runs, **Then** the org stays unusable, and the org page names the failing check ("only some repositories selected") with what to change.
4. **Given** the owner closes the browser before the setup address loads, **When** GitHub's `installation` webhook arrives, **Then** the same check runs.
5. **Given** a verified org, **When** the installation is suspended or deleted on GitHub, **Then** the org becomes unusable, provisioning for it pauses, and the org page shows why (error mails: spec 006).
6. **Given** a user who is not a platform admin, **When** they try to link an org, **Then** the server answers `403`.
7. **Given** an org that is already linked, **When** a platform admin links it again, **Then** the server answers `409`.

---

### User Story 2 — Create a project with its repositories and teams (Priority: P1)

A platform admin creates a project in a verified org: a unique name, a description, one or more repositories of the org, the names of the two teams (proposed from the project name) and optionally a parent team. Lanyard shows what it will create and warns about repositories already mapped in another project. After confirming, Lanyard creates both teams on GitHub and gives them their roles on the repositories.

**Why this priority**: PRJ-1 to PRJ-4, PRJ-10. The teams are where access is granted.

**Independent Test**: Create project "Demo" with two repositories in `sandbox-org` and check on GitHub that `demo-developers` has Write and `demo-maintainers` has Maintain on both.

**Acceptance Scenarios**:

1. **Given** a verified org, **When** the platform admin opens "New project", **Then** they can pick repositories from the org's repositories as GitHub lists them for the installation.
2. **Given** a repository already mapped in another project, **When** the admin previews, **Then** Lanyard warns and names that project, and still allows it.
3. **Given** a team name that already exists in the org, **When** the admin previews, **Then** Lanyard refuses it and asks for another name (taking over existing teams comes after the MVP, OD-401).
4. **Given** a parent team slug, **When** the admin previews, **Then** Lanyard checks that it exists; both teams will be created under it, and the parent team gets no repository access.
5. **Given** the admin confirms, **Then** the project exists at once with its resource "being set up"; Lanyard creates both teams (visible to org members), stores their GitHub IDs, and gives the developers team `push` (Write) and the maintainers team `maintain` (Maintain) on every mapped repository.
6. **Given** all of these tasks are done, **Then** the project's GitHub resource shows "ready".
7. **Given** a ready project, **When** the platform admin adds a repository, **Then** both teams get their roles on it; **When** they remove one, **Then** Lanyard first shows how many people lose access to it, and after confirming removes both teams' roles on it.

---

### User Story 3 — Appoint, renew and remove maintainers (Priority: P1)

A platform admin appoints a maintainer by TUM ID with an end date at most 12 months ahead. If the person has never signed in, Lanyard creates a placeholder that their first sign-in claims. Once the person has linked GitHub and the maintainers team exists, Lanyard adds them to it. The platform admin can renew an appointment with a new end date or remove it early. Maintainers cannot appoint maintainers.

**Why this priority**: PRJ-5 and DD-30. Without a maintainer, nobody can decide a request, so no project is open for requests.

**Independent Test**: Appoint `student1` (linked) and an unknown TUM ID to "Demo"; check the team on GitHub; renew one, remove the other.

**Acceptance Scenarios**:

1. **Given** a platform admin and a project, **When** they appoint `student1` with an end date in 6 months, **Then** a maintainer membership exists in "provisioning", and Lanyard adds `student1`'s GitHub account to the maintainers team (inviting them to the org if needed).
2. **Given** that the person joins the team, **Then** the membership becomes active; its end date is the date the admin set.
3. **Given** an unknown TUM ID, **When** the admin appoints it, **Then** a placeholder user is created, the appointment shows "waiting for the GitHub link", and nothing goes to GitHub until the person signs in and links GitHub; then the addition is queued.
4. **Given** an end date in the past or more than 12 months ahead, **Then** the server answers `422`.
5. **Given** an active appointment, **When** the admin renews it with a new end date, **Then** the end date moves, within 12 months from today; **When** the admin tries to renew their own appointment, **Then** the server answers `403`.
6. **Given** an appointment, **When** the admin removes it, **Then** the membership ends with `REVOKED`, Lanyard removes the person from the maintainers team (or cancels the pending invitation), and from the org if they have no other pending or active membership there and are not an owner.
7. **Given** a maintainer of the project, **When** they try to appoint, renew or remove a maintainer, **Then** the server answers `403`; they can read the list.
8. **Given** the person already holds an active or provisioning maintainer membership in this project, **When** they are appointed again, **Then** the server answers `409`.

---

### User Story 4 — Everyone sees the orgs and projects (Priority: P1)

Anyone, also without signing in, sees the linked GitHub orgs and their projects, with the description, the names of the maintainers and whether the project is open for requests.

**Why this priority**: ORG-1 and PRJ-1. Developers pick their project here (spec 005).

**Independent Test**: Signed out, open `/projects` and find "Demo" with its maintainer.

**Acceptance Scenarios**:

1. **Given** linked orgs and projects, **When** anyone opens `/projects`, **Then** they see each org with its projects, each with description, maintainer names and an "open for requests" state.
2. **Given** a search term, **When** they filter, **Then** only matching projects remain.
3. **Given** a signed-out visitor, **When** they read an org, **Then** they see no installation details; a platform admin sees them.

---

### User Story 5 — Requests switch on and off; the project says why it is not open (Priority: P2)

A maintainer of the project switches requests on or off. A project is open for requests only when the org's installation is verified, both teams are set up, the project has an active maintainer, and requests are switched on. Platform admins see which of these is missing.

**Why this priority**: REQ-1; it decides whether spec 005 lets anyone request.

**Independent Test**: Remove the only maintainer of "Demo" and see the project become "not open: no maintainer".

**Acceptance Scenarios**:

1. **Given** a maintainer of the project, **When** they switch requests off, **Then** the project is not open for requests; open requests stay open and can still be decided (spec 005).
2. **Given** a project whose last active maintainer is removed, **Then** it is not open for requests, and the platform admins' org page flags "no maintainer".
3. **Given** a project whose teams are still being created, **Then** it is not open for requests and shows "being set up".

---

### Edge Cases

- **The installation ID in the setup address is made up.** It only triggers a check; Lanyard asks GitHub for the org's installation itself and trusts nothing from the address.
- **The org is renamed on GitHub.** The stored login is updated from the webhook; the org is known by its numeric ID.
- **GitHub changes the team slug** (for example special characters in the name). Lanyard stores the slug GitHub returns.
- **A team creation fails** (for example a name taken in between). The task fails and is reported (spec 006); the project stays "being set up" and is not open.
- **A maintainer is appointed before the teams exist.** The addition waits until the maintainers team is created.
- **A maintainer is removed before they joined.** The pending addition is cancelled, or the pending invitation is cancelled.
- **A removed maintainer also holds a developer membership in the same project.** The developer membership stays; the org exit sees it and keeps the person in the org.
- **The person to remove from the org is an owner.** Nothing is removed (GA-12; spec 003 checks it).
- **A repository mapped in two projects.** Allowed with a warning; both projects' teams get roles on it.
- **Until spec 006 is live**, nothing ends an appointment at its end date. TIMELINE.md asks platform admins to choose end dates after the planned go-live of spec 006.

---

## Requirements *(mandatory)*

### Functional Requirements

**Organizations**

- **FR-001**: Only platform admins MUST be able to link a GitHub org, by its login; Lanyard MUST resolve and store the numeric org ID and refuse an org that is already linked (`409`) or does not exist (`422`).
- **FR-002**: Lanyard MUST show the installation link of the App and a tutorial for the GitHub org owner with the checklist of GITHUB_APP.md section 11 (ORG-6); the owner needs no Lanyard account.
- **FR-003**: Verification MUST find the org's installation through GitHub (`GET /orgs/{org}/installation`) and check that the account is the linked org (by numeric ID, type `Organization`), the installation is not suspended, `repository_selection` is `all`, and the granted permissions include those of GITHUB_APP.md section 3 (ORG-3).
- **FR-004**: Verification MUST run on signed installation or installation repository events and when a platform admin asks for it. Lanyard MUST check the live installation state before changing access. The public `/github/installed` address MUST redirect to the acknowledgement page without making a GitHub call or changing state.
- **FR-005**: A passing check MUST store the installation ID and register the installation with Provisioning; a failing one MUST store the failing check for the org page. An installation that is deleted or suspended MUST make the org unusable and pause its provisioning.
- **FR-006**: An org renamed on GitHub MUST get its new login from the webhook.

**Projects and the GitHub resource**

- **FR-007**: Only platform admins MUST be able to create a project, in a verified org, with a unique name, a description, at least one repository of the org and the names of the two teams (defaults `<slug>-developers` and `<slug>-maintainers`), optionally under an existing parent team (PRJ-1 to PRJ-3, DD-42).
- **FR-008**: `GET /api/organizations/{id}/repositories` MUST list the repositories that the installation can see, for the platform admin to choose from.
- **FR-009**: Creating a project MUST accept `preview=true`, which returns the teams to create, the repositories mapped in other projects and any refusal, and changes nothing (DESIGN.md section 6.1).
- **FR-010**: A team name whose slug already exists in the org MUST be refused in the MVP (OD-401).
- **FR-011**: Creating the project MUST store the project, its one GitHub resource, both teams (without GitHub IDs yet) and the repositories, and queue `CREATE_TEAM` for both teams, in one transaction.
- **FR-012**: When a team is created, Lanyard MUST store its GitHub ID and slug and queue `SET_TEAM_REPO_ROLE` for every mapped repository: `push` for the developers team, `maintain` for the maintainers team (PRJ-4). Teams MUST be visible (`closed`, DD-22); the parent team MUST get no repository role.
- **FR-013**: The GitHub resource MUST show "being set up" until both teams exist and all their roles are set, then "ready" (DD-32).
- **FR-014**: Platform admins MUST be able to change the repositories later; removing a repository MUST support `preview` with the number of people who lose access to it, and MUST queue `REMOVE_TEAM_REPO` for both teams; adding one MUST queue both roles (PRJ-2).

**Maintainers**

- **FR-015**: Only platform admins MUST be able to appoint, renew and remove maintainers in the MVP (org admins come after the MVP); maintainers MUST get `403` (DD-30).
- **FR-016**: An appointment MUST take a TUM ID and an end date after today and at most `maxAppointment` (12 months) after today; Lanyard MUST create a placeholder user for an unknown TUM ID (DD-3). A platform admin who appoints themself MUST receive `403`.
- **FR-017**: An appointment MUST store, in one transaction, an assigned grant (`ASSIGNED`, `NEW`, `APPROVED`, decided by the appointer, with the end date) and a maintainer membership in `PROVISIONING` with that end date, cancel a pending removal from the org for the person, write an audit event, and queue the addition to the maintainers team if the person has linked GitHub and the team exists.
- **FR-018**: When a person links GitHub, and when the maintainers team of a project is created, Lanyard MUST queue the additions of the maintainer memberships that waited for it.
- **FR-019**: A renewal MUST store an assigned `RENEW` grant with a new end date at most `maxAppointment` after the renewal day and move the membership's end date; nobody MUST renew their own appointment (`403`).
- **FR-020**: Removing a maintainer MUST end the membership with `REVOKED` through the common end routine (FR-024).

**Membership lifecycle (shared with specs 005 and 006)**

- **FR-021**: A membership MUST become `ACTIVE` when Provisioning reports that the person is in the team of their role (`ADDED` or `JOINED`), with `startsAt` set to that time. If the membership has no end date yet (a developer grant with a duration, spec 005), `endsAt` MUST be set to `startsAt` plus the grant's duration, counted in Europe/Berlin calendar time to the same time of day (DD-6): joining at 2027-01-15 10:00 with 12 months ends at 2028-01-15 10:00, not at the end of that day. Appointment end dates stay dates and end at the end of that day.
- **FR-022**: A membership in `PROVISIONING` MUST end with `INVITATION_EXPIRED` when GitHub reports the invitation as failed, and with `PROVISIONING_FAILED` when the person's GitHub account is gone (OD-402).
- **FR-023**: Outcomes MUST be applied idempotently; a catch-up job MUST apply outcomes that were not applied, at least every 5 minutes.
- **FR-024**: Ending a membership MUST, in one transaction: set `ENDED`, `endedAt` and the end reason; cancel its pending or failed addition or queue `REMOVE_MEMBER` for the team of its role (which removes the team from a pending invitation, and cancels the invitation only if no other `PROVISIONING` or `ACTIVE` membership of the person in the same org remains, because that membership may wait for the same invitation; spec 003 FR-012); queue `REMOVE_FROM_ORG` if the person has no other `PROVISIONING` or `ACTIVE` membership of either role in a project of the same org (MEM-2; the cleanup mode is automatic in the MVP); and write an audit event.

**Machine access to project memberships**

- **FR-030**: `GET /api/projects/{id}/members` MUST require the shared bearer secret configured through `/run/secrets/project-members-api-secret`. A missing, invalid, or unconfigured secret MUST return `401` with code `invalid_project_members_token` and `WWW-Authenticate: Bearer`. For an authenticated request, an unknown project MUST return `404`. The response MUST be a JSON array with one row per `ACTIVE` membership whose end time is in the future, ordered by TUM ID and then role. Each row MUST include `tumId`, nullable `name` and `email`, and `role` (`developer` or `maintainer`). Responses MUST set `Cache-Control: no-store`. [GitHub issue #1](https://github.com/ls1intum/lanyard/issues/1)

**Public lists and open state**

- **FR-025**: `GET /api/organizations` and `GET /api/projects` MUST be public and list the orgs (login, state, project count) and the projects (name, description, org, maintainer names, open for requests) (ORG-1, PRJ-1).
- **FR-026**: A project MUST count as open for requests only when its org's installation is verified, its GitHub resource is ready, it has at least one active maintainer, and `acceptsRequests` is on (REQ-1); the reasons MUST be visible to platform admins and the project's maintainers.
- **FR-027**: A maintainer of the project MUST be able to switch `acceptsRequests`; it MUST default to on at creation.

**Audit**

- **FR-028**: Lanyard MUST write audit events for: org linked, installation verified or failed, project created, repositories changed (with old and new values), maintainer appointed, renewed and removed, membership started and ended, requests switched on or off.

**Client**

- **FR-029**: The client MUST offer the platform pages "Organizations", "Add organization" (with the tutorial), "New project" and the maintainers panel of the members page, the project settings page with the requests switch and the setup state, the public `/projects` page and the `/installed` page, built from the mockups with the parts that come after the MVP left out.

### Key Entities

- **GitHubOrg** *(new)*: numeric GitHub org ID, login, installation ID once verified, and the result of the last check.
- **Project** *(new)*: name (unique), description, `acceptsRequests`.
- **Resource / GitHubResource** *(new)*: the project's one GitHub resource in one org, with an optional parent team.
- **GitHubTeam** *(new)*: one per role, with its GitHub ID and slug once created.
- **GitHubRepository** *(new)*: a mapped repository by numeric ID and full name.
- **Grant** *(new)*: here the assigned grants of maintainer appointments and renewals; spec 005 adds requested grants.
- **Membership** *(new)*: here the maintainer memberships; spec 005 adds developer memberships.

---

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A platform admin links an org, and with an owner at hand the org is verified within 10 minutes, following only the in-app tutorial.
- **SC-002**: A new project with two repositories is "ready" on GitHub within 2 minutes of confirming, with exactly the roles of PRJ-4.
- **SC-003**: An appointed maintainer with a linked GitHub account is invited or added within 1 minute.
- **SC-004**: Integration tests show that a maintainer, a signed-in user and a signed-out visitor are refused every platform-admin action of this spec, and that nobody can renew their own appointment.
- **SC-005**: No end date beyond 12 months from the day of the appointment or renewal can be stored, through any endpoint.
- **SC-006**: axe reports zero violations on every page of FR-029 in light mode, dark mode and at 390 px.

---

## Constraints

- **GitHub only through Provisioning**: Organization and Access Management queue tasks; they never call GitHub.
- **Organization Management never calls Access Management** (DESIGN.md section 5): the Web API checks permissions first; what follows from organization changes runs in subscribers.
- **Platform admins decide no developer request** (ORG-7); appointing a maintainer does not make the appointer one.
- **Fixed roles** (PRJ-4): Write for developers, Maintain for maintainers; no setting changes them.

---

## Open Decisions

- **OD-401 — Existing team names.** Taking over a team with a diff (PRJ-3, DD-7) comes after the MVP. Default: the MVP refuses a team name that exists in the org; the platform admin picks another name. Existing teams stay as they are, and nobody loses access when the MVP goes live. Once enforcement is switched on for the org, teams that Lanyard did not create are deleted unless exempt ([enforcement](../README.md#after-the-mvp-enforcement-prj-6)).
- **OD-402 — Unaccepted invitations in the MVP.** Lanyard's own 3-day timeout (DD-15) comes after the MVP. Default: the MVP ends a membership when GitHub itself drops the invitation (after 7 days, found among the failed invitations); the person can then request again (developers) or be appointed again (maintainers).
- **OD-403 — One call to create a project.** DESIGN.md section 6.3 has separate calls for the project, its repositories and the team preview and apply, because the preview there shows a takeover diff. Default for the MVP: one `POST /api/organizations/{id}/projects` with `preview`, and the separate `teams/preview` and `teams/apply` calls come with takeover. DESIGN.md section 6.3 should be updated to match.
- **OD-404 — Default of the requests switch.** Default: on at creation, because the project is open only once it also has teams and a maintainer.

---

## Assumptions

- Spec 003 is done, including its read-only queries and the staging checks.
- Org admins (owners) are not read in the MVP; `GET /api/me` lists no org admin roles and the **O** column of DESIGN.md section 6 is nobody.
- An end date is a calendar date; access ends at the end of that day in Europe/Berlin (research.md R3).
