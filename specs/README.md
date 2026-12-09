# Lanyard MVP — implementation plan

Status: draft, 2026-11-27. The first iteration of [MVP.md](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D) as six spec-kit features, in the order they are built. Each folder has the files of the spec-kit format: `spec.md` (what and why), `plan.md` (how, and which files), `research.md` (decisions), `data-model.md`, `contracts/`, `quickstart.md` (how to check it), `tasks.md` (the task list) and `checklists/requirements.md`.

The specs implement [REQUIREMENTS.md](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D), [DESIGN.md](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D), [GITHUB_APP.md](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D) and [PROJECT_LAYOUT.md](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D) and do not repeat them; they say what each step builds, how to test it and what is still open. The links assume that these documents sit at the repository root, as PROJECT_LAYOUT.md section 1 says; spec 001, task T001, copies them there.

---

## The order

```text
001 Skeleton ──▶ 002 TUM sign-in and GitHub link ──▶ 003 GitHub provisioning ──▶ 004 Orgs, projects, maintainers ──▶ 005 Request and approval ──▶ go-live 22.12.2026 ──▶ 006 Expiry and retry (before 22.01.2027)
```

| # | Spec | Core step (MVP.md) | What it builds | Requirements | Hours (TIMELINE.md) | Done when |
|---|---|---|---|---|---|---|
| 001 | [Skeleton](001-skeleton/spec.md) | C0 | Repository, server and client builds, module rules, Compose stacks, CI with images, generated API client, test stack with Keycloak, GitHub stubs and a movable clock | TEC-1 to TEC-10 | 9 | CI is green and publishes images |
| 002 | [TUM sign-in and GitHub link](002-tum-sign-in-github-link/spec.md) | C1 | Keycloak sign-in with token cookies, the user by TUM ID, the permanent GitHub link, the picture confirmation, the platform admin role, `GET /api/me`, the audit log | ACC-1 to ACC-4, ORG-7 | 7 | A person is linked TUM ID ↔ GitHub ID |
| 003 | [GitHub provisioning](003-github-provisioning/spec.md) | C2 (part) | GitHub App authentication with per-task tokens, the outbox and worker, the GitHub team connector, the invitation watcher, webhooks; the staging checks of GITHUB_APP.md section 13 | PRJ-10; the GitHub side of REQ-4 and MEM-2 | 9 for C2, together with 004 | Queued tasks reach GitHub; joins are noticed |
| 004 | [Orgs, projects and maintainers](004-orgs-projects-maintainers/spec.md) | C2 (rest) | Linking an org with the install tutorial and check, projects with repositories and their two teams, maintainers appointed by platform admins, the public list, the membership lifecycle | ORG-1 to ORG-3, ORG-6, PRJ-1 to PRJ-5, REQ-1 (open state), MEM-1 | see 003 (checkpoint 11.12.) | A project is open for requests |
| 005 | [Request and approval](005-access-request/spec.md) | C3 | The code of conduct from the AET page, the request (12 months from joining the team), the review with the GitHub picture, approve or reject with a comment, the invitation | COC-1 to COC-3, REQ-1 to REQ-4, ACC-4, MEM-1 | 8 (checkpoint 18.12. on staging) | A student gets GitHub access through a maintainer |
| — | Go-live | | Production App, VM, first org and project | | 4 | 22.12.2026 |
| 006 | [Expiry and retry](006-expiry-and-retry/spec.md) | C4 | The expiry job, removal from the team and the org, the daily re-queue of failed tasks, error mails | MEM-2, REQ-6 (errors only) | 4 | Access ends by itself; failures are mailed |

Every MVP requirement of REQUIREMENTS.md section 10 ("core version") is covered. Two are covered only in part, as MVP.md intends: PRJ-3 without the takeover of existing teams (spec 004, OD-401), and REQ-6 with error mails only.

Maintainer appointments moved from C1 (PROJECT_LAYOUT.md section 6) to spec 004, because an appointment needs a project.

---

## From a TUM account to GitHub access

The mapping of the TUM identity (OIDC through AET Keycloak) to a GitHub account, and how access is granted and taken away through the GitHub App. Nothing in this chain takes an identity from the browser.

```mermaid
sequenceDiagram
  actor S as Student
  participant L as Lanyard server
  participant K as AET Keycloak
  participant G as GitHub (Lanyard App)
  actor M as Maintainer

  Note over S,K: 002: TUM sign-in
  S->>L: GET /login
  L->>K: authorization code flow with PKCE
  K-->>L: tokens: TUM ID, name, email, lanyard-admin role
  L->>L: UserAccount by TUM ID (claims a placeholder)

  Note over S,G: 002: GitHub link, permanent
  S->>L: POST /api/me/github/link
  L-->>S: redirect to GitHub (App user authorization, PKCE, account picker)
  S->>G: authorize the Lanyard App
  G-->>L: /github/callback with code
  L->>G: exchange code, GET /user, then revoke the token
  L->>L: LinkedAccount(GITHUB, numeric ID, login)

  Note over S,M: 005: request and decision
  S->>L: request with the hash of the code of conduct
  L->>L: Grant PENDING (12 months) + ConductAcceptance
  M->>L: approve, picture confirmed
  L->>L: Grant APPROVED, Membership PROVISIONING, task ADD_MEMBER

  Note over L,G: 003: provisioning through the App
  L->>G: installation token (members: write)
  L->>G: POST /orgs/{org}/invitations (invitee_id, team_ids)
  G-->>S: GitHub's invitation mail
  S->>G: accept
  G-->>L: webhook organization member_added (or the 15-minute poll)
  L->>L: Membership ACTIVE, endsAt = join + 12 months

  Note over L,G: 006: the end
  L->>L: expiry job: Membership ENDED (EXPIRED)
  L->>G: remove from the team, then from the org if no other membership there
```

| Link | Key | Stored in | Spec |
|---|---|---|---|
| TUM account → Lanyard user | TUM ID from the Keycloak token (lower case) | `user_account.tum_id` (unique) | 002 |
| Lanyard user → GitHub account | numeric GitHub user ID from `GET /user` | `linked_account` (unique both ways, never changed) | 002 |
| Lanyard user → project access | grant and membership | `access_grant`, `membership` | 004, 005 |
| Membership → GitHub team | task with org, installation, team and GitHub ID | `provisioning_task` | 003 |

---

## What the specs add to or change in the design

Write these back into DESIGN.md, GITHUB_APP.md and the diagrams when the specs are accepted.

| Change | Where | Spec |
|---|---|---|
| A project is created with its repositories and teams in one call with `preview`; `teams/preview` and `teams/apply` come with takeover | DESIGN.md 6.3 | 004, OD-403 |
| New endpoint `GET /api/organizations/{id}/repositories` | DESIGN.md 6.3 | 004 |
| Verification asks GitHub for the org's installation (`GET /orgs/{org}/installation`) instead of trusting the setup address | GITHUB_APP.md 5 | 004 |
| New event `OrganizationEvents.TeamReady` | DESIGN.md 5 | 004 |
| `ProvisioningTask` gets `lane`, `failure_kind`, `outcome`, `outcome_at`, `outcome_applied_at`, `last_requeued_at`, `last_reported_at` | diagram 04b, DESIGN.md 7.5 | 003, 006 |
| `GitHubOrg` gets the result of the last installation check | diagram 04a | 004 |
| The `Grant` table is called `access_grant` (`grant` is reserved in SQL); its role is derived from its origin in the MVP | DESIGN.md 7.5 | 004 |
| An end date means "until the end of that day in Europe/Berlin" | DESIGN.md DD-6 | 004 |
| `Resource` kinds are mapped as joined tables (the open "entity mapping" point) | DESIGN.md 13 | 004 |
| Before removing a person from an org, the connector reads their role and skips owners, because the MVP does not read owners otherwise | GITHUB_APP.md 6 | 003 |

---

## After the MVP: enforcement (PRJ-6)

The MVP only changes what Lanyard created: the two top-level teams of each project and their roles on the project's repositories. It deletes no team and removes no other access. Unknown teams, direct collaborators, extra permissions of single users and the org base permission stay as they are until an org admin switches enforcement on for an org.

Enforcement is the reconciliation slice (slice 6). Its rules are only in [spec 010](010-enforcement/spec.md): every org starts in dry run; once enforcing, unknown teams are deleted and every repository keeps only the two project teams of the projects that map it, so unmapped repositories keep no access; owners are never changed. It is stricter than DESIGN.md section 9.4 and GITHUB_APP.md section 8; spec 010 lists the changes to write back.

---

## Open decisions and their defaults

Each spec works with the default until the owner decides otherwise.

| ID | Question | Default |
|---|---|---|
| [OD-101](001-skeleton/spec.md#open-decisions) | Where the React generator comes from before Maven Central | Build it from its repository into `mavenLocal()` in CI |
| [OD-102](001-skeleton/spec.md#open-decisions) | GitHub stubs | WireMock, replaced by recordings from the staging App |
| [OD-201](002-tum-sign-in-github-link/spec.md#open-decisions) | Keycloak claim names and the role | Configurable; `preferred_username`, `name`, `email`, client roles |
| [OD-202](002-tum-sign-in-github-link/spec.md#open-decisions) | Token lifetimes | Access 5 minutes, refresh 8 hours |
| [OD-203](002-tum-sign-in-github-link/spec.md#open-decisions) | Landing after sign-in | `returnTo`, else `/setup` or `/projects` |
| [OD-301](003-github-provisioning/spec.md#open-decisions) | Retry schedule | 6 attempts over about an hour |
| [OD-302](003-github-provisioning/spec.md#open-decisions) | Invitation watcher interval | 15 minutes plus webhooks |
| [OD-303](003-github-provisioning/spec.md#open-decisions) | Permission for team repository roles | Request both until the staging App answers |
| [OD-401](004-orgs-projects-maintainers/spec.md#open-decisions) | Existing team names without takeover | Refuse; choose another name |
| [OD-402](004-orgs-projects-maintainers/spec.md#open-decisions) | Unaccepted invitations without Lanyard's timeout | End the membership when GitHub drops the invitation (7 days) |
| [OD-403](004-orgs-projects-maintainers/spec.md#open-decisions) | One call to create a project | Yes, with `preview` |
| [OD-404](004-orgs-projects-maintainers/spec.md#open-decisions) | Requests switch at creation | On |
| [OD-501](005-access-request/spec.md#open-decisions) | A maintainer requesting in their own project | Refuse |
| [OD-502](005-access-request/spec.md#open-decisions) | Telling maintainers about requests without mail | Counts in the Manage menu |
| [OD-503](005-access-request/spec.md#open-decisions) | Format of the conduct page | Sanitized HTML; Markdown rendered first |
| [OD-504](005-access-request/spec.md#open-decisions) | Refresh of the conduct page | At start and hourly |
| [OD-601](006-expiry-and-retry/spec.md#open-decisions) | Mail when no maintainer is left | No mail in the MVP |
| [OD-602](006-expiry-and-retry/spec.md#open-decisions) | Grouping of error mails | One mail per recipient every 15 minutes |
| [OD-603](006-expiry-and-retry/spec.md#open-decisions) | Time of the daily re-queue | 02:00 Europe/Berlin |

---

## Needed from others

From MVP.md ("Offen, bevor die Iteration beginnen kann") and TIMELINE.md:

| What | From whom | Needed by | Spec |
|---|---|---|---|
| Keycloak client, the `lanyard-admin` role and the TUM ID, name and email claims | ITG | 002 | OD-201 |
| AET platform org with two owners, staging App, sandbox org | AET org owners | 003 | T001 there |
| URL of the AET code of conduct page | AET (owner) | 005 | T001 there |
| VM with Docker and a DNS name reachable from GitHub | ITG/AET | go-live | |
| TUM mail relay, sender address, credentials | ITG | 006 | T001 there |

---

## After the MVP

Draft of 2026-12-07. Items 1 to 4 of MVP.md, "Was in dieser Iteration bewusst fehlt", without team takeover (PRJ-3) and without Lanyard's invitation timeout (DD-15).

```text
007 Org admins ──▶ 008 Durations and extensions ──▶ 009 Member overview ──▶ 010 Enforcement (PRJ-6)
```

| # | Spec | What it builds | Requirements | Needs |
|---|---|---|---|---|
| 007 | [Org admins](007-org-admins/spec.md) | Owners read from GitHub as org admins; they act as maintainers in every project of their org and appoint maintainers | ORG-4, PRJ-5, REQ-1, REQ-3 | 001 to 006 |
| 008 | [Durations and extensions](008-durations-and-extensions/spec.md) | Presets and custom end dates on requests, approval with another end date, extension requests, late extensions | REQ-2, REQ-3, MEM-1, MEM-3 | 001 to 006 |
| 009 | [Member overview](009-member-overview/spec.md) | Member lists per project, per org and for all orgs, with search and filters | OVW-1, OVW-2 | 007 for the org view |
| 010 | [Enforcement](010-enforcement/spec.md) | Dry run, enforcing mode, legacy exemptions, per-resource check switch | PRJ-6, PRJ-8, LEG-1 | 007 |

Built on 2026-12-07 (migrations 013 to 015). Their open decisions were decided with the defaults. The load criteria (spec 009 SC-002, spec 010 SC-004) run in `LoadIntegrationTest` on the test stack, and every new screen passes the axe check in light, dark and phone layouts. Still open: the staging checks and quickstarts.

### Phase 2

Built on 2026-12-07 (migrations 016 to 019). Builds on specs 001 to 010. Their open decisions were decided with the defaults. Still open: the quickstarts on the staging App and the TUM mail relay.

| # | Spec | What it builds | Requirements |
|---|---|---|---|
| 011 | [Org cleanup modes](011-org-cleanup/spec.md) | Automatic or manual removal from the org after the last membership; the cleanup list | ORG-8 |
| 012 | [Offboarding](012-offboarding/spec.md) | Platform admins end all access of a person at once | ACC-7 |
| 013 | [Revoke, withdraw and justify](013-revoke-withdraw-justify/spec.md) | Early revocation, withdrawing requests, justification text | OVW-3, REQ-7, REQ-8 |
| 014 | [Direct grants](014-direct-grants/spec.md) | Grants without a request, acceptance at next sign-in, direct extensions | REQ-9 |
| 015 | [Audit log and request history](015-audit-and-history/spec.md) | Scoped audit log with export; other memberships on requests | OVW-4, OVW-5 |
| 016 | [Notifications](016-notifications/spec.md) | Request, decision, reminder and digest mails; email settings | REQ-6, MEM-4, REQ-10 |
| 017 | [Deleting projects and removing organizations](017-delete-projects-and-orgs/spec.md) | Project deletion with its access and optionally its teams; removing an org from Lanyard without changing GitHub | PRJ-9 (deletion), ORG-9 |
| 018 | [Unlinking a GitHub account](018-unlink-github/spec.md) | Platform admins remove a wrongly linked GitHub account once the person has no open access | ACC-3 |
| 019 | [Data retention](019-data-retention/spec.md) | Mails deleted after 30 days; accounts and the audit events about them deleted after a year of inactivity | DD-28, DD-41 |

---

## Working with the specs

- Build one folder at a time, in order. Start with its `tasks.md`; the `[P]` tasks can run in parallel.
- With spec-kit installed, `/speckit-implement` works on the folder of the current branch (`001-skeleton` and so on).
- Each `quickstart.md` is the check that a spec is done; the last scenario of specs 002 to 005 runs on the staging App.
- When a default of an open decision is changed, update the spec, then the plan and the tasks.
