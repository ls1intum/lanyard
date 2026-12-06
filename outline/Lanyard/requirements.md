# Lanyard – Requirements

What Lanyard has to do and why. Every requirement has a stable ID (`ACC-…`, `ORG-…`, `PRJ-…`, `REQ-…`, `MEM-…`, `COC-…`, `TEC-…`, and the named NFRs); the [design](design.md), the specs in the repository and comments in the code cite these IDs, so keep them when you edit this page and never reuse a retired one. The [MVP](mvp.md) built the core version of section 10 in December 2026; everything else is still open.

*History:* draft of 2026-11-26. It merges the requirements of 2026-10-22 with the IT group's design of 2026-10-28 (section 12), the owner's decisions of 2026-11-04 and the simplified data model of 2026-11-26 (section 9). Items marked *proposed* go beyond the original notes and the review answers.

## 1. Background and purpose

Lanyard (working name, v3 of the former Request Access) is the AET web app that gives people time-limited access to AET resources and ties each access to a verified TUM identity. The first release covers GitHub projects for students; the design leaves room for other resource kinds (Slack channels, Keycloak groups) and other people (staff, doctoral researchers).

Until now all AET apps lived in the [ls1intum](https://github.com/ls1intum) organization. Because of CI limits, web apps now move into their own GitHub organizations. That spreads access over several orgs with no single view of who may do what.

The app closes that gap. It keeps an overview of user rights and connects each TUM account with a GitHub account, and ideally a Slack account.

## 2. Goals and non-goals

The system must make every AET organization and project discoverable, give each person one verified identity, and remove access automatically when it expires.

**Goals**

- Show all AET GitHub organizations and their projects in one place.
- Link each TUM account to one GitHub account and, ideally, to a Slack account.
- Let people request access to a project for a chosen duration, with maintainer approval, and extend it later.
- Require acceptance of the code of conduct and the guidelines before access is granted.
- Let platform admins add orgs and projects and map the projects to repos.
- Manage the GitHub teams and repo roles of each project from the app.
- Make new resource kinds, account providers and notification channels additions, not rebuilds of the core.

**Non-goals**

- Managing repository permissions beyond the two fixed project roles (PRJ-4).
- Replacing Keycloak or GitHub as identity provider.
- Hosting the code of conduct text; it stays at its source.
- Nested groups of arbitrary depth. The structure is a project with its resources; a project's GitHub teams live in one GitHub organization and can sit under one parent team (section 3).
- Support tickets in GitLab (ITG work package AP6). They are a later, separate module that is not specified yet.
- v2 forms other than access to resources: TUM guest accounts, SSH keys, announcements. VM access comes later as a Keycloak group resource (PRJ-11).
- Importing existing members at launch; everyone requests again.
- Exporting the v2 "CSV import line" or any other file for manual provisioning.
- Choosing how new versions reach the VM (TEC-7).

## 3. Concepts, roles and actors

The structure is **project → resources**. A project owns resources, each handled by a connector for its kind. The first release has one kind, GitHub: the project's two teams in one GitHub organization and the repos they get access to. Every project has a developers team (Write on the mapped repos) and a maintainers team (Maintain); the two teams can sit under a parent team of the project. Later kinds are Slack channels and Keycloak or monitoring groups. An organization is a GitHub concept: Lanyard links GitHub orgs, and one org can host several projects.

A **membership** is a person's time-limited role in a project: developer or maintainer. A person can hold several memberships, also in the same project with different roles, but at most one active per project and role. A **grant** is one decision about a membership: a developer's request or extension, or the appointment of a maintainer. A higher role includes the lower ones: an org admin can do everything a maintainer can, in every project of the org, and a maintainer everything a developer can.

Four roles use the app.

| Role | Who | Can do |
| --- | --- | --- |
| User (developer) | Any TUM account | Links GitHub, confirms their GitHub picture, accepts the code of conduct, requests developer access to projects and extensions, withdraws open requests, sees their own memberships |
| Project maintainer | Appointed in Lanyard by a platform admin or by an org admin of the project's org (PRJ-5), never by another maintainer | Reviews and approves developer requests and extensions for the project, grants access directly to people who had access before, sees its members and its audit log. Does not decide their own request: a maintainer already has more than developer access in the project |
| Organization admin | An owner of the GitHub org, read from GitHub (ORG-4) | Maintainer of every project in the org. Appoints, renews and removes the maintainers of the org's projects, sets enforcement and legacy exemptions |
| Platform admin (Lanyard admin) | Holder of one Keycloak role (ORG-7) | Links orgs, creates projects, maps repos and sets up their teams, appoints maintainers, sees everything, offboards and deletes users. Does **not** approve requests or grant access unless also appointed as maintainer |

Only the platform admin role comes from Keycloak, and the org admins come from GitHub. Maintainers are stored in Lanyard.

External systems:

| System | Responsibility |
| --- | --- |
| AET Keycloak | Authenticates TUM accounts and carries the platform admin role |
| GitHub | One GitHub App, installed in each org: it invites members, manages teams and sets repo roles, and tells Lanyard who owns each org; students sign in with it to link their account |
| Slack | Account link and project channels (later phase) |
| Keycloak groups | VM access (later phase) |
| Code of conduct source | A public page on an AET website that holds the text. Its address is a configuration value; the owner still has to provide it (section 9) |

## 4. Functional requirements

52 requirements in eight areas; 29 are must-haves for a first release.

### Organizations

| ID | Requirement | Priority |
| --- | --- | --- |
| ORG-1 | All AET GitHub orgs and their projects are listed in the app, visible to everyone, also before signing in. | Must |
| ORG-2 | Platform admins link an existing GitHub org. | Must |
| ORG-3 | Linking requires the GitHub App to be installed in the org on all repositories with all required permissions; the org cannot be used until the installation is verified. | Must |
| ORG-4 | The org admins of an org are the owners of the GitHub org. Lanyard reads them from GitHub and matches them to users by their linked GitHub account; it does not appoint them and never changes owners. An org admin acts as maintainer in every project of the org and appoints its maintainers (PRJ-5). Changed on 2026-11-26: org admins were appointed in Lanyard with an end date. | Must |
| ORG-5 | One set of guidelines applies to every project of the enterprise. Developers must accept it on top of the code of conduct. Like the code of conduct, it is a page set in the platform configuration; nobody edits it in Lanyard. Changed on 2026-11-27: the guidelines belonged to the org, and on 2026-11-26 to the project. | Should |
| ORG-6 | The app shows a step-by-step tutorial for installing the GitHub App, written for the GitHub org owner, who performs the installation. | Must |
| ORG-7 | Platform admins, also called Lanyard admins, are the holders of one Keycloak role (`lanyard-admin`). Lanyard does not store the role as a right; it keeps a copy from each person's last sign-in only to list the platform admins and to send them mail. They cannot approve requests or grant access unless they are also appointed as maintainer. | Must |
| ORG-8 | Each org chooses what happens to a person's org membership when their last project membership ends: automatic removal (default) or a list for manual cleanup. A legacy exemption (LEG-1) does not keep a person in the org (MEM-2). | Should |

### Projects and resources

| ID | Requirement | Priority |
| --- | --- | --- |
| PRJ-1 | Platform admins create projects in a linked org. Projects are listed to everyone with a description and the names of their maintainers. | Must |
| PRJ-2 | Platform admins map a project to one or more repos of the org, and can change the mapping later. The app warns when a repo is already mapped in another project, and shows how many people are affected before a mapping change takes access away. | Must |
| PRJ-3 | Each project has a maintainers team and a developers team on GitHub, optionally under a parent team of the project that gets no repo access. The app creates them; if a team already exists, the app links it and takes over ownership of its membership after the platform admin has seen and confirmed the difference. | Must |
| PRJ-4 | On every mapped repo the developers team gets the Write role and the maintainers team the Maintain role. The two roles are fixed for all projects. | Must |
| PRJ-5 | Platform admins and the org admins of the project's org appoint, renew and remove its maintainers, each with an end date (at most the configured maximum for appointments, default 12 months). Maintainers cannot appoint maintainers. The maintainers team on GitHub holds the project's maintainers. The appointment ends automatically and removes the person from the maintainers team; nobody can renew their own. If a project is left with neither a maintainer nor an org admin, the platform admins are warned and requests cannot be approved until one is appointed. Changed on 2026-11-26: maintainers appointed maintainers. | Must |
| PRJ-6 | The app is the only way to grant access to mapped repos. Access on GitHub exists only through the two project teams. The app detects any other access, such as direct collaborators, other teams or an org base permission above none, removes it automatically and logs each removal. Exempt legacy teams and people (LEG-1) and resources whose check is off (PRJ-8) are skipped. A dry-run mode reports without removing; every new org starts in dry-run mode until an org admin switches enforcement on. | Must |
| PRJ-7 | The design leaves room for one future exception: an "external collaborators" team. It is not built in the first release. | Could |
| PRJ-8 | Org admins can switch the check off for a single resource, for example to exempt a service account or bot team. Only that resource is exempt: the app ignores that team and its members, and any other unmanaged access to the same repos is still found and removed. | Should |
| PRJ-9 | Platform admins archive a project or delete it. Archiving stops new requests and cancels open requests and extension requests; the people who asked are notified with the reason. Current members keep access until their end date. Deleting revokes all access after a warning that names the number of affected people, and can optionally delete the GitHub teams too. | Should |
| PRJ-10 | A project's resources are of kinds that a connector handles (add and remove a member, list members). A new kind can be added without changing the core. The first release has GitHub: the project's two teams and its repos. | Must |
| PRJ-11 | *Proposed:* A Keycloak group can be a project resource, which gives access to VMs. | Could |

### Accounts and identity

| ID | Requirement | Priority |
| --- | --- | --- |
| ACC-1 | Any TUM account can sign in through AET Keycloak. | Must |
| ACC-2 | After TUM sign-in, students sign in with GitHub, which links the two accounts. The server takes the GitHub ID from the sign-in, never from the browser. | Must |
| ACC-3 | One GitHub account per TUM account and the reverse. The link is permanent; neither the user nor an admin can unlink or switch it. To remove it, the whole user is deleted (ACC-8). | Must |
| ACC-4 | Lanyard stores no pictures. Students keep their picture on GitHub, and during setup confirm that it shows their face. Maintainers see that GitHub picture when they review a request. | Must |
| ACC-5 | Students can link a Slack account. Maintainers then also see the student's Slack picture when they review a request. | Could |
| ACC-6 | When a platform admin links an existing Slack channel to a project, approval adds the student to it and the end of the membership removes them. The app does not create channels. | Could |
| ACC-7 | Platform admins offboard a person: all their access is revoked at once. Offboarding ends access but is not a ban. The person may sign in and request access again, and maintainers see on such a request that and when the person was offboarded. | Should |
| ACC-8 | Platform admins delete a user. All the user's access is revoked immediately, as when offboarding, and the user record and links are removed. | Should |

### Access requests

| ID | Requirement | Priority |
| --- | --- | --- |
| REQ-1 | A signed-in user who linked a GitHub account and confirmed their GitHub picture can request developer access to a project that is open for requests: the GitHub App installation of the project's org is verified, both project teams are set up, the project has at least one maintainer or org admin, and requests are switched on. Org admins and maintainers decide per project whether requests are switched on. A user can hold memberships in several projects. Only developer access can be requested; maintainers are appointed (PRJ-5). | Must |
| REQ-2 | In the MVP the user chooses no duration: access lasts 12 months from the day the user joins the developers team. After the MVP, the user chooses how long access lasts: a preset or a custom end date. The presets are set in the platform configuration and are the same for every org (default 1, 4, 6, 9 and 12 months); org admins cannot change them. A preset counts from the day the user joins the team. A custom end date is fixed; it must lie in the future and no more than the configured maximum for access (default 12 months) after the day of the request. | Must |
| REQ-3 | A project maintainer reviews each request, including the user's GitHub picture and, if linked, their Slack picture, and approves or rejects it. One maintainer's approval is enough. Nobody decides their own request. Approval needs an explicit confirmation of the picture. Nobody, not a maintainer and not a platform admin, can approve an end date beyond the maximum of REQ-2, counted from the day of the request. A rejection requires a comment; the user sees it and can resubmit. Changed on 2026-11-26: a reason from a fixed list with an optional comment. | Must |
| REQ-4 | On approval the app invites the GitHub account to the org if needed and adds it to the project's developers team. | Must |
| REQ-5 | *Proposed:* Users see the status of their requests and their current and past memberships, but not who granted them. | Should |
| REQ-6 | Project maintainers are notified of new requests and extension requests and of the coming end of their own appointment, and get a weekly digest of members whose access ends soon (MEM-4). Users are notified of decisions and of the coming end of their access (MEM-4). Errors are reported to the maintainers of the project and to the platform admins. Notification channels are abstracted so Slack can be added. | Should |
| REQ-7 | *Proposed:* The user can add a free-text justification to a request. | Should |
| REQ-8 | *Proposed:* The user withdraws an open request. | Should |
| REQ-9 | A maintainer grants access directly, without a request, to a user who has signed in, linked a GitHub account and held a membership in any project before. The maintainer chooses the duration as in REQ-2, with the day of the grant in place of the request day. The person must accept the code of conduct and the guidelines at their next sign-in (COC-1). Until then the grant waits for the acceptance and nothing happens on GitHub; the invitation is sent only after the acceptance. Access starts after the acceptance. A grant that is not accepted within a configured time (default 30 days), or before its custom end date, lapses; the maintainer is told and can grant again. | Should |
| REQ-10 | Every admin and maintainer chooses which emails they receive, the weekly digest (MEM-4) included. Error emails cannot be switched off. | Should |

### Code of conduct and guidelines

| ID | Requirement | Priority |
| --- | --- | --- |
| COC-1 | Users must confirm the code of conduct and the guidelines when they request access, when they request an extension, and after a direct grant at their next sign-in, before the access starts (REQ-9). A later change of the text does not trigger a new confirmation. | Must |
| COC-2 | The code of conduct text is fetched automatically from its source, a public page on an AET website, and shown as is. The address of the page is a configuration value. | Must |
| COC-3 | The confirmation is required even when the user only gets access to an org outside ls1intum. | Must |
| COC-4 | *Proposed:* The app records that and when each user accepted, with the grant, but does not archive text versions. | Should |

### Membership lifecycle

| ID | Requirement | Priority |
| --- | --- | --- |
| MEM-1 | Every membership, developer or maintainer, has an end date; none is unlimited. For a preset duration it is the day the person joins the team plus the duration (in the MVP always 12 months); for a custom end date it is exactly that date, fixed when the grant is approved. Org admins are GitHub owners and have no membership for that role. | Must |
| MEM-2 | The app removes the user from the project's team of their role automatically when the end date passes, even if an extension is still open. It removes them from the org when they have no other pending or active membership in a project of that org, of either role, and are no owner of it, unless the org chose manual cleanup (ORG-8). An active legacy exemption (LEG-1) does not stop the removal from the org; exemptions only affect the check of repository access. | Must |
| MEM-3 | Users can request an extension of an active membership, by a preset duration or by a new end date after the current one. The resulting end date never lies beyond the same maximum as in REQ-2, counted from the day of the extension request; nobody can approve a later date. A project maintainer must approve every extension. An extension request that is still open when the membership ends stays open; approving it adds the user again as a new membership. Archiving the project cancels it (PRJ-9). | Must |
| MEM-4 | Users and maintainers get reminders before a membership of either role expires; for maintainer appointments the people who can renew it are told as well. Maintainers also get a weekly digest that lists the members of their projects whose access ends within the reminder window. The number and timing of reminders are configurable. | Should |
| MEM-5 | *Proposed:* Every request, approval, rejection, grant, extension, removal, check result and configuration change is logged with time, actor and, for configuration, old and new values. | Should |

### Legacy transition

| ID | Requirement | Priority |
| --- | --- | --- |
| LEG-1 | During a transition period, org admins can mark specific legacy teams and people as exempt from PRJ-6. Each exemption has an end date, and all exemptions are listed in the overview. Existing members are not imported, so this is what keeps their access until they request it again. | Must |

### Overview and audit

| ID | Requirement | Priority |
| --- | --- | --- |
| OVW-1 | Project maintainers see every member of their projects; org admins see all projects of their org; platform admins see everything. Each row shows TUM identity, GitHub account, project and end date. | Must |
| OVW-2 | *Proposed:* Members can be searched and filtered by TUM ID, GitHub login, project or expiry. | Should |
| OVW-3 | *Proposed:* Project maintainers and above can revoke a membership before its end date. | Should |
| OVW-4 | *Proposed:* A maintainer sees a person's memberships in other projects (project, status, dates, no audit details) when that person has applied to the maintainer's project. | Should |
| OVW-5 | *Proposed:* Maintainers see the audit log of their projects; org admins that of their org; platform admins search, filter and sort the whole log, by who acted and on whom. | Should |

## 5. Key user flows

Access needs a verified identity and a maintainer's approval, and it ends unless an extension is approved.

```mermaid
flowchart LR
  subgraph S[User requests access]
    direction LR
    s1[Sign in with TUM - Keycloak] --> s2[Link GitHub, confirm picture] --> s3[Pick project] --> s4[Accept conduct and guidelines] --> s5[Maintainer reviews request and picture] --> s6([Added to project developers team])
  end
  subgraph P[Platform admin sets up an org]
    direction LR
    p1[Link GitHub org] --> p2[Org owner installs GitHub App using the tutorial] --> p3[App verifies installation] --> p4[App reads the org owners] --> p5([Org usable, owners are org admins])
  end
  subgraph O[Platform admin sets up a project]
    direction LR
    o1[Create project] --> o2[Map repos] --> o3[App creates or links the two teams] --> o4[Appoint project maintainers] --> o5([Requests switched on])
  end
  subgraph E[Membership expires or is extended]
    direction LR
    e1[Membership is active] --> e2{Extension asked?}
    e2 -- no --> e4[End date passes] --> e5([Removed from developers team])
    e2 -- yes --> e6{Maintainer approves?}
    e6 -- yes, before the end --> e3[End date moves out] --> e1
    e6 -- no --> e4
    e4 --> e7[Open extension stays open] --> e8{Approved later?}
    e8 -- yes --> e9([Added again as a new membership])
  end
```

## 6. Non-functional requirements

The app handles personal data and removes access rights, so security, privacy and reliable expiry matter most. No numeric targets are set yet.

| Area | Requirement |
| --- | --- |
| Authorization | Every action is checked against the four roles: project maintainers act only on their projects, org admins on their org, users see only their own data. Platform admins see everything but approve nothing unless they are also maintainers. |
| Security | GitHub App keys, client secrets and tokens are kept as secret files outside the image and the repository (a key vault is a later hardening step, DD-23). Each GitHub App gets the minimum permissions needed to invite members, manage the project teams, set team roles on repos and read who else has access. |
| Privacy | TUM IDs and GitHub accounts are personal data. Lanyard stores no pictures; maintainers see the picture the user has on GitHub. Request details are deleted one year after the user's last membership ends. The audit log is kept for a configurable time, one year by default, and a daily job shortens it to that time. The TUM-to-GitHub link and the user record are kept while the user uses Lanyard: they are deleted after two years without sign-in, once no membership is pending or active and the request details are gone (DD-28). The app states the purpose and limits access (GDPR). |
| Reliability | The expiry job is idempotent and retries failed removals a few times with growing pauses. After that the failure is reported to the maintainers of the project and to the platform admins, and every daily check reports it again until a person has fixed the cause. The tool never gives up silently and never works around a failure on its own. |
| Failure handling | Errors from GitHub or other systems are shown to the user as understandable messages, per resource. A membership is active as soon as its required resource (the GitHub team of its role) was provisioned; other resources that failed are retried and shown as incomplete. A successful part is never rolled back. If a connected system cannot be reached, only the platform admins are warned and the check changes nothing for that system. |
| Auditability | Every grant, extension, rejection and removal is traceable to a time and an actor. |
| API limits | GitHub API calls respect rate limits per installation, with backoff and queuing. |
| Operations | The app runs on a single VM within the AET infrastructure, with monitoring and nightly backups. After a failure it is running again within one working day. No Kubernetes. |
| Credential hygiene | The app acts on GitHub only as a GitHub App with the minimum permissions it needs (least privilege). No personal or admin GitHub account, token or password is ever used, because a personal account can leave or be compromised. App keys and secrets can be rotated without downtime and are rotated when a person with access to them leaves the team. |
| Configuration | Duration presets, the maximum for access, the maximum for appointments, reminder number and timing, the address of the code of conduct and audit retention are set in a configuration file read at start. They are the same for every org. |
| Extensibility | New resource kinds, account providers, notification channels and request fields can be added without rebuilding the core. |
| Maintainability | Spring Boot receives regular security releases; the build keeps dependencies current and fails on known vulnerable ones. |
| Testability | Login-dependent flows can be tested without real TUM accounts. Time-dependent behavior, such as expiry, can be tested with a controllable clock. Unit and integration tests are complete for the domain rules and all connectors. |
| Accessibility | Every screen meets WCAG 2.2 level AA in light and dark mode, works with the keyboard alone and on a phone, and follows the AET UI/UX guidelines. An automated check (axe-core) runs on every screen in the build. |
| Documentation | Architecture decisions (ADRs) and documentation are complete and linked in the repository. Users, maintainers and admins each get their own documentation. The repository has AGENTS.md files and skills for future development. |

## 7. Integrations and constraints

| System | Used for | Constraint |
| --- | --- | --- |
| AET Keycloak | TUM sign-in; the platform admin role | The app needs a client registered in AET Keycloak. The role `lanyard-admin` is delivered in the access token. A service-account client that may only manage group membership is needed once Keycloak groups are added. |
| GitHub sign-in | Proving ownership of a GitHub account | Uses the user authorization flow of the GitHub App; runs after TUM sign-in; links the two identities. |
| GitHub App (per org) | Inviting members, managing project teams and repo roles, reading repo access to detect bypasses | Installed by the GitHub org owner, guided by the in-app tutorial (ORG-6); an org without a verified installation cannot be used. Lanyard reads the org owners as the org admins and never changes them. |
| Code of conduct source | Showing the current text | Read from a public page on an AET website, without authentication. The address is a configuration value; the owner still has to provide it. |
| Slack (optional) | Linking the account, adding to and removing from project channels | Needs a Slack app that may manage channel members. |
| GitLab (later) | Support tickets as issues | Not specified yet. |

The app must manage access to ls1intum as well as to the new web-app orgs.

### Technology and deployment constraints

| ID | Constraint |
| --- | --- |
| TEC-1 | v3 is built from scratch. No code, deployment files or pipelines are taken over from v2. |
| TEC-2 | The server is a Java Spring Boot application, chosen for its maturity and its regular security fixes. |
| TEC-3 | The client is a React application. It calls the server through an API client generated from the server's OpenAPI document by AET's own OpenAPI generator for React, a separate repository; no off-the-shelf generator is used. |
| TEC-4 | The database is PostgreSQL. |
| TEC-5 | The app is containerized and runs on one VM, packaged with Docker Compose: server, database and reverse proxy. Nothing in the design may depend on Kubernetes, Helm or another orchestrator. |
| TEC-6 | Scheduled work, such as the expiry job, runs inside the server process and catches up after a restart. |
| TEC-7 | A CI workflow builds, tests and publishes the container images to the GitHub Container Registry. Deployment onto the VM does not rely on GitHub Actions or GitHub runners. The mechanism, either own triggers on own runners or pull-based deployment, is decided separately. |
| TEC-8 | The client follows the AET UI/UX guidelines and is built with TUM AET UI for React (`@tumaet/ui-react`, published on npm, with the design tokens and accessible components of the Angular library `@tumaet/ui-angular`). Where the tokens or components fall short of WCAG 2.2 AA (NFR Accessibility), Lanyard overrides them, records the deviation and reports it to the library. |
| TEC-9 | The repository contains the architecture decision records and the documentation for users, maintainers and admins. |
| TEC-10 | The repository contains AGENTS.md files and skills for future development. |

## 8. High-level data model

Membership is the record that carries the end date; a grant is one decision about it.

```mermaid
erDiagram
  USER ||--o{ LINKED_ACCOUNT : owns
  USER ||--o{ GRANT : "asks for or receives"
  GRANT }o--|| PROJECT : for
  GRANT |o--o| ACCEPTANCE : "accepted with"
  GRANT }|--o| MEMBERSHIP : "creates or extends"
  USER ||--o{ MEMBERSHIP : holds
  PROJECT ||--o{ MEMBERSHIP : has
  PROJECT ||--|{ RESOURCE : owns
  RESOURCE }o--o| GITHUB_ORG : "GitHub resource lives in"
  GITHUB_ORG }o--o{ USER : "owned by, the org admins"
  GITHUB_ORG ||--o{ LEGACY_EXEMPTION : exempts
  USER ||--o{ EMAIL_SETTING : chooses
  USER {
    string tum_id
    string name
    string email
    date offboarded_on "kept, shown on later requests"
    date last_sign_in "empty for a placeholder"
  }
  LINKED_ACCOUNT {
    string provider "github, later slack"
    string external_id
    string username
  }
  GRANT {
    string type "new or renew"
    string origin "requested or assigned"
    string status "pending, approved or rejected"
    string duration "optional, a preset counted from joining the team"
    date ends "optional, a fixed end date"
    string rejection_comment
  }
  MEMBERSHIP {
    string role "developer or maintainer"
    date start
    date end "always set"
    string status "provisioning, active or ended"
  }
  PROJECT {
    string name
    bool accepts_requests
  }
  RESOURCE {
    string kind "github teams and repos, later slack channel, monitoring group"
  }
  GITHUB_ORG {
    string login
    string app_installation
    string enforcement_mode "after the MVP"
    string cleanup_mode "after the MVP"
  }
  ACCEPTANCE {
    datetime accepted_at
    string what_was_accepted
  }
  LEGACY_EXEMPTION {
    string subject "legacy team or person"
    date ends_on
  }
  EMAIL_SETTING {
    string kind "e.g. new requests, weekly digest"
    bool enabled "errors always on"
  }
```

Field lists are a first cut, not a schema; DESIGN.md section 7 has the class diagrams. A grant is a developer's request or extension, or an appointment or direct grant by someone allowed to give it. Requests and direct grants carry an acceptance (COC-1, REQ-9). The platform admin role comes from Keycloak; Lanyard keeps only a copy from the last sign-in to list and mail platform admins (ORG-7). The org admins come from GitHub (ORG-4).

## 9. Decisions, open questions and assumptions

### Decisions from the review

| Question | Decision |
| --- | --- |
| Automatic access or maintainer approval? | Maintainer approval for every request; one maintainer is enough. |
| What does a user request? | Developer access to a project. Projects own resources; on GitHub each has a maintainers team and a developers team in one GitHub org, mapped to repos. Users can join several projects. |
| Who is a maintainer? | Maintainers of a project, and org admins, who are the owners of the GitHub org and act as maintainers of all its projects (ORG-4). A higher role includes the lower ones. Platform admins link orgs, create projects and appoint maintainers, but do not approve unless they are appointed maintainers. |
| GitHub roles of the teams | Fixed globally: developers Write, maintainers Maintain. |
| Extensions | Always approved by a maintainer. A request left open at expiry stays open; approving it adds the user again. Archiving the project cancels it (PRJ-9). |
| Who may sign in? | Any TUM account. |
| Switching GitHub accounts | Not supported, also not by an admin; the whole user must be deleted. |
| Slack | Link the account and add the user to the project channel; remove at the end (later phase). |
| Code of conduct changes | Acceptance only at request, at extension and before a direct grant starts; no re-acceptance when the text changes. |
| Profile picture | Lanyard stores none. Maintainers review the user's GitHub picture (and Slack picture, if linked) before approval. The user confirms in setup that it shows their face. |
| Data retention | Request details: one year after the last membership. Audit log: configurable, one year by default. TUM-to-GitHub link and user record: deleted after two years without sign-in, once no membership is pending or active and the request details are gone (DD-28). |
| Existing ls1intum members | Not imported; everyone requests again. A transition period with named legacy teams and people covers the gap (LEG-1, a must-have, because enforcement would otherwise remove them). |
| Access that bypasses the app | Removed automatically and logged. Every org starts in dry-run mode and an org admin switches enforcement on (PRJ-6). A resource can be excluded from the check (PRJ-8); only that resource is ignored, and other unmanaged access to the same repos is still removed. |
| Who appoints project maintainers? | Platform admins and the org admins of the project's org; maintainers do not (PRJ-5). Decided on 2026-11-26. |
| End of the last project membership | The user is also removed from the GitHub org, unless the org chose manual cleanup (ORG-8). An active legacy exemption does not prevent this; exemptions only affect the check of repository access (MEM-2). |
| App name | Lanyard (working name). Not required to be a Greek god name. |
| Rejections | A required comment; the user sees it (REQ-3). Decided on 2026-11-26; before, a reason from a fixed list. |
| v2 CSV import line | Dropped (non-goal). |
| Acting on GitHub | Only as a GitHub App with minimum permissions, never through a personal or admin account, token or password. A personal account can leave or be compromised, and least privilege limits what a leaked key can do (section 7, PRJ-6, NFR Credential hygiene). |
| Deployment mechanism | CI builds, tests and publishes images to GHCR; the deployment onto the VM does not use GitHub Actions or runners and is decided separately (TEC-7). |
| Public list | Organizations, projects and maintainer names are visible without signing in (ORG-1, PRJ-1). |
| Access periods | In the MVP there is no choice: access lasts 12 months from the day the user joins the developers team. After it, presets from the platform configuration, the same for every org (default 1, 4, 6, 9, 12 months), or a custom end date up to 12 months ahead (REQ-2). Org admins cannot change the presets. A preset counts from the day the user joins the team. A custom date is fixed: access ends that day even if the invitation is accepted late. An extension may not move the end beyond 12 months from the day it is requested (MEM-3). Nobody can approve a later date, not a maintainer and not a platform admin (REQ-3). |
| Maximum durations | Two settings: the maximum for access (REQ-2, MEM-3) and the maximum for maintainer appointments (PRJ-5), both 12 months by default. |
| Code of conduct source | A public page on an AET website; its address is a configuration value (COC-2). The owner still has to provide the address. |
| Code of conduct source unreachable | The last stored copy is used. Only without any stored copy are requests blocked. |
| Platform admins | One Keycloak role (ORG-7). Lanyard keeps a copy of the role from the last sign-in, only to list the platform admins and to mail them; the copy grants nothing. They do not approve requests or grant access. |
| Roles in Keycloak | As few as possible: only the platform admin role. Maintainers live in Lanyard, org admins on GitHub. |
| Structure | A project with its resources. An organization is a GitHub concept: a project's teams live in one GitHub org, optionally under a parent team. No nested groups of arbitrary depth. Decided on 2026-11-26. |
| Client | React with accessible components and the AET design tokens (TEC-3, TEC-8). The API client is generated by AET's own OpenAPI generator for React (TEC-3). |
| Unlimited access | Not possible through Lanyard. Developers and maintainers have an end date (MEM-1, PRJ-5); org admins are GitHub owners and are managed on GitHub. Direct grants are for maintainers only and audited (REQ-9). |
| Direct grants | Only to a person who has signed in, linked GitHub and held a membership in any project before. The person accepts the code of conduct and the guidelines at the next sign-in; until then the grant waits, and access starts only after it (REQ-9, COC-1). |
| Offboarded people | Offboarding ends all access but is not a ban. The person may request access again; maintainers see on the request when the person was offboarded (ACC-7). |
| Reminders | Users and maintainers are reminded before access or an appointment ends. Maintainers also get a weekly digest of the members of their projects whose access ends soon (MEM-4). |
| Archiving a project | Open requests and extension requests are cancelled and the people are told why; members keep access until their end date (PRJ-9). |
| Scope | GitHub first. Slack, Keycloak groups and support tickets are later phases. |
| GitHub App | One App for organizations and student sign-in, owned by a new AET platform organization with at least two owners. A staging App with a sandbox organization is used for acceptance tests. The private key is a secret file on the VM. |
| GitHub teams | Both teams are visible (closed): org members can see each other on GitHub anyway. An existing team is only adopted after the platform admin has seen and confirmed the diff (PRJ-3). |
| Build and browser sign-in | Gradle. The Keycloak access token (a JWT) lives in an HttpOnly cookie that the server sets and validates on every request. |
| Installing the GitHub App | Done by the GitHub org owner; the app provides a tutorial (ORG-6). |
| Project teams on GitHub | The app creates them; existing teams are linked and taken over. No other access may exist on mapped repos (PRJ-6). A future "external collaborators" team is planned for, not built (PRJ-7). |
| Other v2 request types | Out of scope. |
| Org admins | The owners of the GitHub org, read from GitHub; Lanyard never makes or removes owners (ORG-4). Decided on 2026-11-26. |
| Several roles | A person can hold several memberships, also developer and maintainer in the same project, at most one active per project and role. A higher role includes the lower ones: org admin, maintainer, developer. Decided on 2026-11-26. |
| Database, packaging | PostgreSQL, Docker Compose on one VM. |

### Open questions

- The address of the public AET page with the code of conduct (COC-2). The owner provides it; it is needed before the request flow goes live, because without a stored copy requests are blocked.
- Questions to the ITG ([ITG alignment](itg-alignment.md)): Are organization and project enough, or are nested groups needed (not built; see section 12)? Is it acceptable that the org admins are the GitHub org owners, managed on GitHub? Does the ITG accept that nobody can approve access beyond 12 months, which is stricter than its draft (section 12)?
- Can the AET Keycloak provide the role `lanyard-admin` in the access token, and which claim holds the TUM ID, name and email?
- Can the GitHub App change org owners (GITHUB_APP.md section 13, item 9)? GitHub's documentation lists the calls for Apps but says that only owners may change roles. Lanyard does not change owners either way; the answer matters for the security assessment of the App key.

### Assumptions

- Users authenticate with Keycloak first and GitHub second, never the reverse.
- GitHub is the source of truth for actual membership; the app reconciles against it.
- A request is for one project; in the MVP it carries no duration. Extensions are new grants on the same membership.
- AET Keycloak provides the TUM ID, the name and the email address as claims in the token (to be confirmed with the Keycloak administrators).
- Maintainers are appointed by TUM ID, possibly before the person has signed in for the first time.

## 10. Suggested milestones

Phases follow the priorities above and carry no dates yet. Before phase 1 there is a **core version** (below the table): the thinnest path that gives a student time-limited access. It is a cut through phase 1, so everything in it counts towards the 29 must-haves. The ITG work packages (section 12) map to them: AP1 and the check against bypasses of AP3 are phase 1, AP2 is phase 2, AP5 is phase 3, AP4 is phase 4, AP6 is phase 5.

| Phase | Scope | Count |
| --- | --- | --- |
| 1: first release | Orgs and GitHub App link with tutorial, projects with repo mapping and teams, bypass detection with dry run and legacy exemptions, platform admin role from Keycloak, TUM and GitHub sign-in with picture check, request with duration and maintainer approval, code of conduct sync and consent, automatic removal and extensions, member overview, resource abstraction | 29 must-haves |
| 2: operations | Guidelines, org cleanup mode, per-resource check switch, project archive (cancelling open requests) and delete, status view, notifications, reminders and the weekly digest with email settings, acceptance record, audit log views, search, cross-project view, revoke, justification, withdraw, direct grants with acceptance at the next sign-in, offboarding and user deletion | 19 should-haves |
| 3: extras | Slack account link and project channels, external collaborators team | 3 could-haves |
| 4: Keycloak | Keycloak groups as resources, which gives VM access | 1 could-have |
| 5: support | IT tickets through GitLab issues (not specified) | none yet |

**Core version (a cut through phase 1).** A student signs in with their TUM account, links GitHub, confirms the picture and the code of conduct, and requests a project; a maintainer approves; the GitHub App adds the student to the project's team; the system removes them at the end date. It needs: the platform admin role from Keycloak (ORG-7), the TUM sign-in and the permanent GitHub link with the picture confirmation (ACC-1 to ACC-4), a platform admin who adds an org with the installation check and tutorial (ORG-2, ORG-3, ORG-6), the public list of orgs and projects (ORG-1, PRJ-1), a project with repository mapping and the two teams with their fixed roles (PRJ-2 to PRJ-4, PRJ-10), maintainers with end dates appointed by the platform admin (PRJ-5), the request without a choice of duration (access lasts 12 months from joining the team, REQ-2), the code of conduct from the AET page, the maintainer's decision and the invitation (REQ-1 to REQ-4, COC-1 to COC-3), and the automatic removal at the end date (MEM-1, MEM-2). Left for the following iterations: org admins read from GitHub (ORG-4), team takeover with the diff, extensions (MEM-3), bypass detection and legacy exemptions (PRJ-6, LEG-1), the member overview (OVW-1) and all should- and could-haves, including every mail except errors. The build order is in PROJECT_LAYOUT.md section 6.

## 11. Findings from the existing system (v2)

Source: [ls1admin/request](https://github.com/ls1admin/request), read at the state of 2026-09-21 (release 1.7.1). The repo calls itself "AET Request" and "request-v2"; the start page says it was renamed from "Request Access".

### What v2 is

v2 collects requests for chair resources through web forms. Each form validates input, stores a row in PostgreSQL, and opens a ticket in Redmine or Jira for someone to fulfill manually. v3 must grant and revoke GitHub membership directly.

| Form | Auth | What v2 does with it |
| --- | --- | --- |
| VM request, VM access | TUM login | Stores the request, opens a ticket |
| Artemis developer | Optional | Stores GitHub username, Slack email, contact person, advisor and subteams; opens a ticket with a "CSV import line" (TUM ID, name, email, GitHub, Slack, teams) for manual provisioning |
| TUM guest account | Optional | Stores guest personal data, opens a ticket |
| Support request | Optional | Opens a ticket |
| SSH keys, external links admin, announcements | Login / admin | Stored per user; admins edit the start page links |

Stack: React 19, Vite, shadcn/ui and `react-oidc-context` in the client; FastAPI, async SQLAlchemy, Alembic and PostgreSQL in the server; Helm chart with migration job, retention cron job, network policy, HPA and PDB; images built to GHCR with semantic-release; Playwright E2E with an `AUTH_BYPASS` test mode. The first release is 2025-12-12. v3 does not reuse any of it (TEC-1).

### Gaps v3 must close

| v2 behavior | Evidence | v3 consequence |
| --- | --- | --- |
| v2 does not act on GitHub itself: a person reads the ticket and adds the user by hand | Artemis developer form, "CSV import line" | v3 adds and removes GitHub members itself, only as a GitHub App with minimum permissions and never through a personal account (PRJ-6, NFR Credential hygiene). |
| GitHub username is typed in and checked against the public GitHub API in the browser; the server stores `github_verified = True` without checking | `GitHubStep.tsx`, `artemis_developer_requests.py` | Nobody proves they own the account. ACC-2 (GitHub sign-in) fixes this; the server takes the GitHub ID from the sign-in, never from the client. |
| TUM login is optional for Artemis requests; anonymous requests carry an unverified name and email | `get_optional_current_user` | No TUM-to-GitHub link exists. ACC-1 and ACC-2 make TUM login mandatory before linking. |
| Profile picture and display name are only warned about, using the GitHub avatar | `verifyGitHubUsername` | ACC-4 asks the student to confirm their GitHub picture and REQ-3 has a maintainer review it. |
| Status field (pending, approved, rejected, completed) exists but no endpoint changes it; the start page lists "view status", "edit" and "withdraw" as coming soon | models, routes, `announcements.ts` | v2 never had an in-app approval flow. v3 has one (REQ-3, MEM-3). |
| No end date, no removal, no code of conduct acceptance | models | MEM-1 to MEM-3 and COC-1 to COC-4 are new. |
| Retention deletes request rows after 365 days (`RETENTION_DAYS`); SSH keys and links are exempt | `retention.py`, privacy page | v3 keeps the membership record until one year after the last membership and the TUM-to-GitHub link longer (NFR Privacy). |
| Unauthenticated GitHub API calls from the browser hit the 60 per hour per IP limit and show a 403 message | `verifyGitHubUsername` | v3 calls GitHub only from the server, through GitHub Apps. |

### What v3 takes from v2: lessons, not code

- v2 used a Keycloak role as the admin check. v3 keeps that for the platform admin only (ORG-7) and stores the other roles in the app.
- Data retention for personal data was a real requirement in v2.
- The v2 privacy page lists the data categories and contacts, which is a useful checklist for the v3 text.
- The v2 Artemis subteam list (apollon, ares, athena, atlas, hephaestus, hyperion, iris and others) is a likely seed for v3 projects.
- v2 had an automated test mode that skipped login. v3 needs some way to test login-dependent flows (NFR Testability).

### Not yet answered

Nothing from this analysis is still open.

## 12. Alignment with the IT group's design

The IT group (ITG) wrote a requirements and architecture document on 2026-10-28 (`2026-10-request-access-v3 design der ITG`). This section traces each ITG requirement to Lanyard. **Same** means the intent is identical, **Adapted** that it changed in form, **Deferred** that it is planned for a later phase, **Not adopted** that it is left out on purpose.

| ITG | Status | Lanyard |
| --- | --- | --- |
| ID-01 Login only through Keycloak | Same | ACC-1 |
| ID-02 Link external accounts | Same | ACC-2 |
| ID-03 Extensible account model | Same | NFR Extensibility; the data model has linked accounts per provider |
| ID-04 Admin from a Keycloak role | Same | ORG-7 |
| ID-05 Root maintainer from a second Keycloak role | Adapted | Org admins are the owners of the GitHub org, read from GitHub, and are maintainers of all its projects (ORG-4). One Keycloak role only, to keep Keycloak minimal |
| ID-06 Linked account is permanent | Same | ACC-3 |
| ID-07 Only the admin deletes a user | Adapted | ACC-8 (phase 2); also an idle-account purge (DD-28) |
| RG-01 Resources abstracted | Same | PRJ-10 |
| RG-02 Nested groups | Not adopted | Projects with their resources; organizations are GitHub orgs, and a project's teams can sit under one parent team |
| RG-03 Access inherits down the tree | Adapted | An org admin is maintainer of all projects of the org; as an owner they already have access to every repo (ORG-4) |
| RG-04 Admin builds the tree, assigns no maintainers | Adapted | Platform admins link orgs, create projects and appoint maintainers (ORG-2, PRJ-1, PRJ-5) |
| RG-05 Maintainer inherits to subgroups | Adapted | As RG-03 |
| RG-06 Per group: requests on or off | Same | REQ-1 |
| RG-07 Presets and reminders in a configuration file | Same | NFR Configuration, REQ-2, MEM-4; the presets are global, not per org |
| RG-08 Warning with count before changing resources | Same | PRJ-2 |
| RG-09 Maintainers assign maintainers; root by Keycloak role | Adapted | PRJ-5: platform admins and org admins appoint maintainers; maintainers do not |
| RG-10 Only maintainers grant, admins do not | Same | REQ-3, ORG-7 |
| RG-11 Warn on multiple assignment | Same | PRJ-2 |
| RG-12 Always a maintainer | Same | PRJ-5 |
| RG-13 Maintainer approves own requests | Not adopted | REQ-3: nobody decides their own request; a maintainer already has more than developer access in the project |
| RG-14 No moving of groups | Not needed | A project belongs to one org for good |
| RG-15 Delete a group, revoke, warn with count | Same | PRJ-9 (phase 2) |
| RG-16 Delete a resource, optionally in the target system | Same | PRJ-9 (phase 2) |
| AN-01 Request when the group allows | Same | REQ-1 |
| AN-02 Needs the linked account | Same | REQ-1 |
| AN-03 Free-text justification | Adapted | REQ-7, optional (phase 2) |
| AN-04 End date or configurable presets | Same | REQ-2; default presets 1, 4, 6, 9, 12 months; the MVP has no choice, 12 months from joining the team |
| AN-05 One approval is enough | Same | REQ-3 |
| AN-06 Maintainer sets a longer duration | Not adopted | Nobody approves an end date beyond the maximum of 12 months from the request day, not even a maintainer (REQ-2, REQ-3). Stricter than the ITG draft; the ITG has to accept it (see below) |
| AN-07 Reject, optionally with a reason | Adapted | REQ-3: a comment is required |
| AN-08 Direct grant to known users | Adapted | REQ-9 (phase 2): the person held a membership in any project before, and access starts only after they accept the code of conduct at their next sign-in |
| AN-09 Withdraw a request | Same | REQ-8 (phase 2) |
| AN-10 Extensible request model | Same | NFR Extensibility |
| AN-11 Unlimited grants by maintainers | Not adopted | Nobody has unlimited access through Lanyard; maintainers are time-limited too (MEM-1, PRJ-5), and org admins are GitHub owners |
| AB-01 Every grant expires, unless unlimited | Adapted | MEM-1, without the exception |
| AB-02 Automatic removal | Same | MEM-2 |
| AB-03 Reminders to users and maintainers | Same | MEM-4; maintainers also get a weekly digest |
| AB-04 Request an extension | Same | MEM-3, capped at 12 months from the day of the extension request without exception |
| AB-05 Offboard a person | Same | ACC-7 (phase 2); offboarding ends access but is not a ban |
| AB-06 Maintainer approves extensions | Same | MEM-3 |
| SS-01 The tool is the source of truth | Same | PRJ-6 |
| SS-02 Daily check, remove bypass, add missing | Same | PRJ-6 (plus webhooks as a faster path) |
| SS-03 Switch the check off per resource | Same | PRJ-8 (phase 2); only that resource is ignored |
| SS-04 Do not import existing access | Same | Non-goals; LEG-1 for the transition |
| AU-01 Log all actions with old and new values | Same | MEM-5 |
| AU-02 Maintainer sees the log of their groups | Same | OVW-5 |
| AU-03 User sees own access, not who granted | Same | REQ-5 |
| AU-04 Admin searches the global log | Same | OVW-5 |
| AU-05 Maintainer sees all grants of a user | Adapted | OVW-4: other projects' status and dates, only for people who applied to the project |
| AU-06 Configurable audit retention, daily job | Same | NFR Privacy |
| BN-01 Email on requests, decisions, reminders | Same | REQ-6 |
| BN-02 Channels abstracted | Same | REQ-6, NFR Extensibility |
| BN-03 Per-user email settings, errors mandatory | Same | REQ-10 |
| GH-01 GitHub org, team, org owner as resources | Adapted | Team in phase 1; org owners are read as the org admins and reported, never changed (ORG-4) |
| GH-04 List of org members in no group, manual cleanup | Adapted | ORG-8: automatic removal is the default, manual cleanup is a choice per org |
| KC-01 Keycloak groups | Deferred | PRJ-11 (phase 4) |
| SL-01 Link Slack | Deferred | ACC-5 (phase 3) |
| SL-02 Slack channels | Deferred | ACC-6 (phase 3) |
| SP-01, SP-02 Tickets in GitLab | Deferred | Phase 5, not specified |
| QA-01 Extensibility | Same | NFR Extensibility |
| CO-01 Server in Java, client in React | Same | TEC-2, TEC-3 |
| CO-02 Complete tests | Same | NFR Testability |
| CO-03 Containerized | Same | TEC-5 |
| CO-04 CI publishes to GHCR | Same | TEC-7 |
| CO-05 ADRs and documentation | Same | TEC-9, NFR Documentation |
| CO-06 Documentation for users, maintainers, admins | Same | NFR Documentation |
| CO-07 AGENTS.md and skills | Same | TEC-10 |
| CO-08 Keycloak and GitLab | Same | Section 7 |

Lanyard adds to the ITG design (the ITG document has no counterpart): the code of conduct and guidelines (COC), also before a direct grant starts, the picture check (ACC-4), GitHub repo roles and team mapping (PRJ-2 to PRJ-4), the handling of pending GitHub invitations, the dry-run mode and legacy exemptions (PRJ-6, LEG-1), the cap on extensions, archiving a project (PRJ-9), the weekly digest for maintainers (MEM-4), and the deletion of idle accounts.

**Stricter than the ITG draft.** The ITG lets a maintainer set a longer duration than the presets allow (AN-06) and grant unlimited access (AN-11), and it does not cap extensions. Lanyard allows none of this: nobody, not a maintainer and not a platform admin, can approve an end date more than 12 months after the day of the request or of the extension request (REQ-2, REQ-3, MEM-3). Longer access needs an extension. This also changes the earlier version of the one-page summary for the ITG ([ITG alignment](itg-alignment.md)), which still allowed a later date with an audit entry. The ITG has to accept this deviation; the ITG alignment now asks for it.
