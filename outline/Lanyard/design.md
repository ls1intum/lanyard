# Lanyard – Design

Status: draft, 2026-11-26, aligned with REQUIREMENTS.md, with the owner's decisions of 2026-11-04 and with the simplified data model of 2026-11-26 (section 13). Implements [REQUIREMENTS.md](REQUIREMENTS.md); the GitHub App has its own specification in [GITHUB_APP.md](GITHUB_APP.md); the repository, server and client structure and the build order are in [PROJECT_LAYOUT.md](PROJECT_LAYOUT.md); requirement IDs (ORG-1, PRJ-6, MEM-2, TEC-5 and so on) refer to REQUIREMENTS.md. Diagrams are Apollon models in [docs/diagrams](docs/diagrams): open the `.apollon` files with the Apollon VS Code extension (`aet-tum.apollon-extension`), edit them there, and export the SVG next to them (command *Apollon: Export Diagram as Image*, or set `apollon.autoExport` to `svg`).

## 1. Summary

Lanyard is a Spring Boot server and a React client on one VM. Students sign in with their TUM account, link one GitHub account and request access to a project. A maintainer approves. The server then adds the student to the project's resources, today the project's developers team on GitHub, and removes them again when the end date passes. The structure is project → resources; a project's GitHub resource lives in one GitHub organization, and each resource kind is handled by a connector. Nobody gets access through Lanyard without an end date: developer and maintainer memberships both end. Org admins are the owners of a GitHub org and are managed on GitHub.

Three ideas carry the design:

1. **GitHub is changed only by one GitHub App, only from the server, only through a retried task queue.** No human account, no personal token, no browser calls. A personal account can leave or be compromised, and the App holds only the permissions it needs (least privilege).
2. **The app owns GitHub access exclusively.** A reconciliation job compares what GitHub grants with what the app expects and removes everything else (PRJ-6).
3. **State, not schedules, drives the jobs.** Expiry, reminders, reconciliation and retention read the database for what is due, so a restart or a missed run loses nothing (TEC-6).

## 2. Design decisions

| ID | Decision | Why | Requirements |
| --- | --- | --- | --- |
| DD-1 | Modular monolith: one Spring Boot application, one package per subsystem | One VM, one team. Subsystem boundaries keep the code splittable without the cost of services. | TEC-2, TEC-5 |
| DD-2 | The React app talks to the server only through a REST API. The server runs the Keycloak sign-in (authorization code flow with PKCE, confidential client) and sets the Keycloak access token (a JWT) and the refresh token in `HttpOnly`, `Secure`, `SameSite=Strict` cookies. The server validates the JWT on every request. When the token has expired it answers `401` with the code `token_expired`, and the client calls the refresh endpoint, where the server renews both cookies with the refresh token. | The browser's scripts cannot read the tokens, and there is no session store. The platform admin role is read from the token on every request (DD-3). Appointments are read from the database, so a change to them takes effect at once. | ACC-1, ORG-7, NFR Security |
| DD-3 | A platform admin, also called the Lanyard admin, is whoever holds the Keycloak role `lanyard-admin`, read from the access token on every request. Lanyard stores no platform admins and has no way to make one. Maintainers are memberships with the role `MAINTAINER` in Lanyard's database, each with an end date, created by an assigned grant (DD-30). Org admins are the owners of the GitHub org, read from GitHub (DD-31). Maintainers are appointed by TUM ID. If the person has not signed in yet, Identity creates a placeholder user with that TUM ID, and the first sign-in with that TUM ID claims it. | Keycloak keeps one role only (ORG-7). The maintainer role is managed in the app, and GitHub already knows who owns an org. Appointing before the first sign-in is how a new project gets its maintainers. | ORG-4, ORG-7, PRJ-5 |
| DD-4 | A student's GitHub sign-in only proves identity: it uses the user authorization flow of the same GitHub App (no separate OAuth App), reads the user ID and login, then revokes the token. | We never need to act as the student, and there is one registration to protect (GA-1). | ACC-2 |
| DD-5 | All writes to GitHub and the other connected systems (Slack, later Keycloak groups) go through an outbox table (`ProvisioningTask`) processed by a worker. | A request is saved even if GitHub is down. Failures are retried and visible. The calls are idempotent. | MEM-2, PRJ-10, NFR Reliability |
| DD-6 | `startsAt` is set when the person is actually in the developers team, not when the maintainer approves. A grant names either a `duration` (a preset) or a fixed end date (`endsAt`). For a preset, the membership's `endsAt = startsAt + duration`: the preset counts from the day the person joins the team. For a fixed end date, `endsAt` is exactly that date, even if the invitation is accepted late. In the MVP the request names no period: the grant gets the duration `maxDuration`, so access lasts 12 months from the day the person joins the developers team. After the MVP the request takes a preset or a custom end date (REQ-2). A custom end date lies after today and at most `maxDuration` after the request day; the cap counted from the request day applies to custom end dates. Because a preset counts from the real start, a 12-month preset ends 12 months after the person joined the team, which can be later than 12 months after the request day; an approval or an invitation accepted on a later day moves the end date. An extension (a `RENEW` grant) adds its duration to the current `endsAt`, or sets a new end date after it; the result is fixed when the extension is requested, stored as the grant's `endsAt` and capped at the request day plus the maximum. On approval the maintainer may set an end date instead of the requested period, but only within the same cap. Nobody can approve an end date beyond the cap, neither a maintainer nor a platform admin. Direct grants and direct extensions follow the same rules, counted from the day of the grant or extension (DD-36). Confirmed by the owner on 2026-11-27. | An invitation can sit unaccepted. With a preset the person should not lose time; with a date they asked for a fixed end. An extension should not waste the unused rest, and the cap stops access from being extended without limit. One maximum without exceptions is easy to check and to explain. It is stricter than the IT group's draft, which let a maintainer set a longer duration (REQUIREMENTS.md section 12). The MVP needs no period picker: every request is the 12-month preset. | REQ-2, REQ-3, REQ-9, MEM-1, MEM-3 |
| DD-7 | Team takeover shows the platform admin who sets up the project a diff first. Members and repo links that the app would remove are listed, and nothing changes until the admin confirms. Instead of taking an existing team over, the admin can keep it as a legacy team with an exemption until a set date (LEG-1) and let the app create a new team. | Taking over an existing team can lock people out. The admin must see it first, or keep the old team for the transition. | PRJ-3, LEG-1 |
| DD-8 | Reconciliation removes unmanaged access automatically, supports dry-run, and skips what active legacy exemptions cover in the repository checks (DD-34) and the teams of a GitHub resource whose check is off (DD-33). Each GitHub org has an enforcement mode (`GitHubOrg.enforcementMode`, added with bypass detection after the MVP), `DRY_RUN` for a new org until an org admin switches it to `ENFORCING`; scheduled and webhook-triggered runs follow it. GitHub org owners cannot be removed by the app, so they are reported only; they are the org admins (DD-31). | PRJ-6 and LEG-1. Org owners always have admin rights; only a human with ownership can change that. | PRJ-6, PRJ-8, LEG-1 |
| DD-9 | The code of conduct is a public page on an AET website, set in the configuration as `conductSourceUrl` (DD-38). The guidelines are one set for all projects of the enterprise, a second public page set as `guidelinesSourceUrl` and handled the same way (ORG-5). The server fetches it, caches it and shows it from the cache. If the page is unreachable, the last stored copy is used; only without any stored copy are new requests, extension requests and acceptances of direct grants blocked. The owner provides the URL (section 13). | A public page needs no credentials and no extra GitHub permission (GITHUB_APP.md, GA-4). A student must not accept text that was never shown. | COC-1, COC-2 |
| DD-10 | The client sends the hashes of the code of conduct and the guidelines the student saw, with a request, an extension request or the acceptance of a direct grant. The server checks them against the current texts and stores the source URL and the hashes, not the texts. | Proves which version was accepted without archiving versions, and stops acceptance of stale text. | COC-1, COC-4, ORG-5 |
| DD-11 | Lanyard stores no pictures. Maintainers see the student's GitHub picture (and the Slack picture once Slack is linked), loaded by their browser from GitHub's image server by user ID. The student confirms in setup that the picture shows their face. | Nothing to store, secure or delete, and the picture stays under the student's control. A student can change it after approval; that is accepted. | ACC-4, ACC-5, REQ-3, NFR Privacy |
| DD-12 | Gradle build, current Spring Boot line, current Java LTS, all pinned in the build. Flyway migrations run at server start. | Matches other AET Spring projects; Flyway keeps schema and code in step on a single instance. | TEC-2, TEC-4 |
| DD-13 | The GitHub App is installed on all repositories of an org. | No extra step when a platform admin maps a new repo. The wider reach is an accepted risk (section 14). | ORG-3, PRJ-2 |
| DD-14 | The server accepts GitHub webhooks; polling stays as the safety net. | Provisioning and bypass detection react within seconds, and a missed webhook costs nothing. | MEM-2, PRJ-6 |
| DD-15 | An invitation that stays unaccepted for 3 days (configurable) ends the membership with the end reason `INVITATION_EXPIRED`, and the app cancels the pending GitHub invitation. | Nothing is left dangling on either side; the student can request again. | MEM-1, REQ-4 |
| DD-16 | Audit events are kept for a configurable time, one year by default. A daily job deletes older ones. | Same one-year default as other personal data, and the time can be set (NFR Privacy). Older removals cannot be traced. | MEM-5, NFR Privacy |
| DD-17 | Notification mails go through the TUM mail relay with an AET sender address. | Reuses an existing relay; the credentials are one more secret. | REQ-6, REQ-10, MEM-4 |
| DD-18 | For project Slack channels the app only links an existing channel and manages its members. | Needs fewer Slack permissions than creating channels. | ACC-6 |
| DD-19 | One GitHub App serves both purposes, with the settings in [GITHUB_APP.md](GITHUB_APP.md). It is owned by a new AET platform organization with at least two owners. Production and staging are separate Apps; staging is installed only in a sandbox organization. | One set of credentials. No personal ownership: a personal account can leave or be compromised, and two owners keep the App manageable. GitHub behavior is tried out before production. | ACC-2, ORG-3 |
| DD-20 | Every installation token is created for one task with only the permissions and repositories that task needs. Repository administration is only in tokens for team setup and for removals. | Least privilege: a leaked token can do little. | NFR Credential hygiene |
| DD-21 | New members are invited with `POST /orgs/{org}/invitations` (user ID, team ID), and the invitation ID is stored on the provisioning task that sent it (`ProvisioningTask.githubInvitationId`). | DD-15 needs the ID to cancel an unaccepted invitation. | MEM-1, REQ-4 |
| DD-22 | Both project teams are created visible (closed). | Every member of an organization can see all members anyway, so a secret team would only hide which project someone is in. | PRJ-3 |
| DD-23 | The private key is a secret file on the VM. A key vault that only signs is a later hardening step. | The VM is the only deployment; simplicity first, rotation when staff change. | NFR Credential hygiene |
| DD-24 | The React client (React 19) uses TUM AET UI for React (`@tumaet/ui-react`, on npm, plain CSS with `--tumaet-ui-*` tokens) for components, styles and the `data-theme` dark mode, and follows the AET UI/UX guidelines. Lanyard's own stylesheet maps the library tokens to semantic tokens and overrides three of them (input border, muted text, dark header); `mockups/src/styles/app-tokens.css` records them and why. Missing parts (header and sidebar shell, access pass, period picker, timeline, project card) are Lanyard components built on the same tokens. Gaps are reported to the library. | The library is the AET house style, with the design tokens and accessible components of the Angular library `@tumaet/ui-angular`. Overrides stay few and visible, so Lanyard keeps WCAG 2.2 AA. | TEC-3, TEC-8, NFR Accessibility |
| DD-25 | One repository holds server, client, deployment files and documents. The server is plain Spring Boot with Spring Data JPA and Hibernate in Java, base package `de.tum.cit.aet.lanyard`. The subsystem boundaries of section 5 are checked by ArchUnit tests in the build, not by a module framework. | One team deploys both parts together. A framework for module checks adds a dependency for rules that a few tests express. | TEC-1, TEC-2, DD-1 |
| DD-26 | The React API client is generated from the server's OpenAPI description by our own OpenAPI generator for React, a separate project modelled on `ls1intum/openapi-generator-angular22` (PROJECT_LAYOUT.md section 3, PL-1). It emits readonly models, unions for `oneOf`, a function per operation, TanStack Query hooks for reads and mutation hooks for writes. The generated client is checked in, and the build fails when it differs from a fresh generation. The first choice, `openapi-typescript` with its companion libraries, is dropped. | Generated code that reads like hand-written code, in one style, with no runtime magic. A changed API shows up as a small, readable diff in the client. The Angular generator itself does not apply to React, but its approach does. | TEC-3 |
| DD-27 | One image, `lanyard`, contains the application server and the web client's static build; the application server serves both. A stock nginx container in front of it only terminates TLS and rate-limits. Changed on 2026-11-30. | One artifact to build, scan, version and deploy; the web client and the API can never run at different versions. nginx terminates TLS and limits rates with a few lines of configuration. | TEC-5 |
| DD-28 | The TUM-to-GitHub link and the user record are deleted after two years without sign-in (configurable), but only once the user has no pending or active membership and the request details are gone. The job runs in Access Management, which knows the memberships, and calls Identity to delete. | The design has no way to learn that a TUM account was deleted. Inactivity is the signal that needs no extra integration. | NFR Privacy |
| DD-29 | Lanyard keeps a copy of whether the token of a user's last sign-in carried the platform admin role. The copy is used only to list platform admins and to address mails to them; it never grants anything. Accepted by the owner on 2026-11-04. | Errors must reach the platform admins (REQ-6), but Lanyard cannot ask Keycloak who holds a role. A change of the role shows up after the person's next sign-in. | ORG-7, REQ-6 |
| DD-30 | Every maintainer membership ends at most `maxAppointment` (12 months) after the day of appointment or renewal. The platform admin and the org admins of the project's org appoint, renew and remove maintainers, each time with an assigned grant; maintainers cannot appoint maintainers, and nobody renews their own appointment. The expiry job ends a due maintainer membership like any other, and the removal from the maintainers team is queued in the same transaction. Reminders go to the person and to those who can renew. A project with neither an active maintainer nor an org admin is not open for requests, and the platform admins are warned. Decided by the owner on 2026-11-26. | Nobody has unlimited access through Lanyard (MEM-1). Renewal by someone else is a second look at whether the role is still needed. Maintainers are a few employees, appointed on request outside the tool, so they do not appoint each other. | ORG-4, PRJ-5, MEM-1, MEM-4, REQ-1 |
| DD-31 | Org admins are the owners of the GitHub org. Lanyard reads them from GitHub (`GET /orgs/{org}/members?role=admin`) when it verifies the installation, every night and on `organization` webhooks, and matches them to users by their linked GitHub account. An org admin acts as maintainer in every project of the org and appoints its maintainers. Org admins are not added to the maintainers teams, because an owner already has full access to every repository of the org. Lanyard never makes or removes an owner (GA-12); a person who should become one asks the platform admin, and an existing owner makes them owner on GitHub. Org admins come after the MVP. Decided by the owner on 2026-11-26; it replaces the appointed org admins with end dates. | GitHub requires owners in every org, and all projects of an org share them, so the org admin belongs to the org and not to a project. Reading them keeps one source of truth: nothing is entered twice, nothing drifts, and there is no end date that Lanyard could not enforce. An owner gets no new power in Lanyard: they can already add anyone to any team on GitHub. | ORG-4, PRJ-4 |
| DD-32 | A project owns resources, at most one per kind: the `GitHubResource` with the project's two teams and its repositories now, a `SlackResource` and a `MonitoringResource` later. Each kind is handled by a connector in Provisioning that adds a member, removes a member and lists members. Approval queues one `ADD_MEMBER` task per resource; on GitHub it is for the team of the membership's role, the developers team or the maintainers team. A membership is `ACTIVE` once the GitHub team task succeeded; other resources that fail are retried and shown as incomplete, and a successful part is never rolled back. | A new kind (Slack channel, monitoring group) is a new connector, not a change to grants or memberships. The GitHub team is what the person came for, so it alone decides when access starts. | PRJ-10, PRJ-11, ACC-6, NFR Failure handling, NFR Extensibility |
| DD-33 | An org admin can switch the access check off for the GitHub teams of one project (`GitHubResource.reconcile`, after the MVP). This exempts only those teams: reconciliation does not correct them, their members or their repository roles and does not report them as unmanaged. What it sees on them is recorded as `EXEMPTED`, linked to the resource. All other access on the same repositories is still checked: direct and outside collaborators, other teams and invitations are found and removed as usual. Memberships still add and remove their members. | A service account or bot in a project's team must not be removed every night, but it must not open a way around Lanyard for anyone else. Recording the findings keeps them visible. | PRJ-8, PRJ-6 |
| DD-34 | Each GitHub org has a cleanup mode for the end of a person's last membership in the org, of either role (`GitHubOrg.cleanupMode`, after the MVP; until then every org works as `AUTOMATIC`). `AUTOMATIC` (the default) queues the removal from the org in the same transaction. `MANUAL` queues nothing. Whether a person still needs the org is decided in one place, Access Management, which counts the pending and active memberships of both roles. Org owners are never removed (GA-12). Reconciliation reports every other org member without such a membership as `ORG_MEMBER_WITHOUT_PROJECT`. In `MANUAL` mode these findings are the cleanup list, where an org admin removes people. In `AUTOMATIC` mode the check removes them if Lanyard managed them before, which also clears the list after a switch; others are only reported. Offboarding and deleting a user remove from the org in either mode. An active legacy exemption does not stop the removal from the org at the end of the last membership: exemptions only affect the repository checks (LEG-1). | ORG-8 lets an org keep people for manual cleanup. Counting maintainer memberships stops the app from removing a maintainer from the org because their last developer membership ended. A list computed by the check needs no extra state. An exemption keeps repository access during the transition; it is no reason to keep someone in the org after their Lanyard access ended. | ORG-8, MEM-2, ACC-7, LEG-1 |
| DD-35 | Archiving a project (after the MVP; it adds an archived state to `Project`) closes it for new requests and extensions and cancels the open grants; each requester gets a mail with the reason. Members keep access until their end dates; teams, mapping and checks stay. Deleting a project first shows how many people lose access, then in one transaction ends all memberships of both roles, cancels grants and invitations and queues the removals. On request it also deletes both GitHub teams. Then the project is deleted with its resources, grants and memberships; the audit log keeps what happened. | Archiving is the safe end of a finished project. Deleting is for mistakes and clean-up and must not surprise anyone. | PRJ-9 |
| DD-36 | A maintainer can grant access without a request to a user who had access before in any project: the person has signed in, linked GitHub and held a membership before. The maintainer can also extend a membership directly. Both are assigned grants (`ASSIGNED`, `NEW` or `RENEW`) with a preset or an end date and a reason, follow the same cap as a request (DD-6), and are audited. A direct grant is `APPROVED` when it is made, but its membership is created only after the person has accepted the code of conduct and the guidelines at their next sign-in; that `ConductAcceptance` belongs to the grant. Only then is the membership provisioned and the GitHub invitation sent. A direct extension needs no new acceptance. Phase 2. | Covers returning members and corrections without a request round trip, while every grant stays traceable. Nobody gets access without having accepted the rules for it (COC-1). | REQ-9, COC-1, MEM-3, MEM-5 |
| DD-37 | An extension (a requested `RENEW` grant) that is still open when its membership ends stays open. Approving it creates a new membership with the approved end date, which is provisioned like a new one; the ended membership stays as it was. Its end date stays within the cap counted from the day of the extension request (DD-6). Revoking the membership, offboarding the user and archiving or deleting the project cancel open extensions; on archiving the requester is told why (DD-35). | MEM-3 keeps late extensions open. A new membership keeps the history true: there was no access in between. | MEM-2, MEM-3 |
| DD-38 | The presets (default 1, 4, 6, 9 and 12 months), the two maximums, `maxDuration` for access and `maxAppointment` for maintainer appointments (12 months each), the reminder offsets, the retention times, the invitation timeout, the code of conduct page (`conductSourceUrl`) and the guidelines page (`guidelinesSourceUrl`) are set in the server's configuration file and read at start, and so is the acceptance timeout of direct grants (`acceptanceTimeout`, 30 days, DD-43), which joins `AccessSettings` with direct grants in phase 2. In the MVP the request shows no presets, and every developer request gets the duration `maxDuration`, counted from the day the person joins the developers team (DD-6). The largest reminder offset, the earliest reminder, is also the window of the weekly digest (DD-44). The diagrams show the values as `AccessSettings` and `RetentionSettings`. The client reads presets and maximum from `GET /api/access-periods`. All values are global configuration only: there is no setting per org and no endpoint that changes them, and the org settings screen shows the presets read-only with a note that the platform configuration sets them. Decided by the owner on 2026-11-04. | The requirement asks for a file read at start. Global values keep the rules the same in every org. | REQ-2, MEM-3, MEM-4, ORG-4, PRJ-5, NFR Configuration |
| DD-39 | `Notifier` sends through channels; the first channel is mail (DD-17), Slack can be added. Each person chooses per kind of message (new request, decision, access ending, appointment ending, invitation pending, no maintainer left, weekly digest of expiring members) whether they get it; all are on by default. Error messages cannot be switched off. The weekly digest goes to the maintainers of each project, as one mail per person that lists the students of their projects whose access ends within the reminder window (DD-44). Org admins get it only for the projects of their org that have no maintainer. It is not sent when the list is empty. The choices are `NotificationPreference`s of the user in Identity, and `UserDirectory` resolves the recipients of a message with them. | Channels live in one place, and the choices live and die with the user. Callers only say who should get which message. The digest lets maintainers see coming ends in one place, in addition to the mails about new requests and their own appointment. | REQ-6, REQ-10, MEM-4, NFR Extensibility |
| DD-40 | Offboarding, run by Identity, sets `offboardedAt`; in the same transaction all the person's memberships of both roles end, their open grants are cancelled and the removal from every team and org is queued. The user and the GitHub link stay. Offboarding ends access; it is not a ban. The person counts as offboarded until they sign in again, that is while `offboardedAt` is later than `lastSignInAt`, and may then request access again. `offboardedAt` records the last offboarding and stays set, and maintainers see on every new request of the person that they were offboarded, with the date. Decided by the owner on 2026-11-04. Deleting a user does the same and then deletes their grants, acceptances, memberships, notification preferences, linked accounts and user record. The queued tasks carry what they need, so the removals still run. Platform admins cannot offboard or delete themselves. A user can ask the platform admins for deletion from their settings. | Offboarding stops all access at once and keeps the history. A date instead of a block leaves the decision about a returning person to the maintainers. Deletion is the only way to remove or switch the GitHub link (ACC-3). | ACC-3, ACC-7, ACC-8, REQ-3 |
| DD-41 | Every audit event records the time, the actor (a person, Lanyard itself or a GitHub webhook), the action, the person acted on, the organization and project, a reason or comment where one was given, and for configuration changes the old and new values. The names and IDs it shows are copied into its details, so it stays readable after the user is deleted, until its retention ends. Maintainers read the events of their projects, org admins those of their org, platform admins all, with search, filters, sorting and export as CSV or JSON. | One append-only table serves MEM-5 and OVW-5, scoped by project and org. | MEM-5, OVW-5, NFR Auditability |
| DD-42 | Platform admins link orgs, create and set up projects, appoint maintainers in any project, offboard and delete users and read everything. They change no org settings and decide on no developer request, unless they are also maintainers of the project. Changed on 2026-11-26: before, org admins created projects and maintainers appointed maintainers. | ORG-7 keeps the platform role out of decisions about access, while the few people who set up projects and appoint maintainers need one place to do it. Org admins are the owners on GitHub and run their org's settings. | ORG-7, ORG-2, PRJ-1, PRJ-5 |
| DD-43 | A direct grant lapses when the person has not accepted within the acceptance timeout (`acceptanceTimeout`, configuration, default 30 days from the grant) or when its end date passes, whichever comes first. The grant then becomes `CANCELLED`; no membership was created and nothing was sent to GitHub. The maintainer who made the grant gets a mail and can grant again; the member list shows the lapsed grant. Archiving the project leaves a waiting grant as it is. Decided by the owner on 2026-11-04. | A grant for someone who never signs in must not wait forever, and the member list should not keep stale entries. A timeout in the configuration follows the invitation timeout (DD-15). | REQ-9, MEM-1, NFR Configuration |
| DD-44 | The mail that tells a person about a direct grant ("you were granted access; sign in and accept the rules") and the mail about a request cancelled because its project was archived both use the kind `REQUEST_DECIDED`. The weekly digest (DD-39) lists the memberships that end within the earliest reminder, that is the largest value of the reminder offsets. It goes to the maintainers of the project, and to the org admins only for projects without a maintainer. Its weekly schedule is a job (section 5); the diagrams model no schedules. Decided by the owner on 2026-11-04. | No new kinds for messages that are decisions about the person's access, and the same setting switches them. The digest window reuses a value that already exists. Org admins, who maintain every project of their org, get only what nobody else would see. | REQ-6, REQ-10, MEM-4 |

## 3. System context

![System context as a use case diagram](docs/diagrams/01-context.svg)

The diagram shows the four roles and the external systems. The generalization arrows say that an org admin can do everything a maintainer can, in every project of the org, and a maintainer everything a student can. The platform admin has no such arrow: they link orgs, set up projects, appoint maintainers, manage users and see everything, but decide on no request unless also appointed maintainer (ORG-7, DD-42). Org admins and platform admins both appoint maintainers; maintainers do not (DD-30). An org admin is an owner of the GitHub org (DD-31). AET Keycloak (sign-in and the platform admin role), GitHub, the code of conduct source and the mail relay are external actors, and Slack and Keycloak groups follow later. GitHub also calls the server (webhooks), so the proxy must be reachable from GitHub.

## 4. Deployment

![Deployment diagram](docs/diagrams/02-deployment.svg)

- One VM runs one Docker Compose project with three containers: `proxy`, `server` (the `lanyard` image), `db`. Only the proxy publishes ports (TEC-5).
- The proxy (stock nginx, DD-27) terminates TLS, rate-limits and forwards requests to the server, which serves the built React files and the API. It also forwards the metrics path `/actuator/prometheus`, but only to the AET monitoring host.
- The server reads secrets from files on the VM, not from environment variables or the image: the GitHub App private key, the GitHub App client secret, the webhook secret, the Keycloak client secret, the Slack token, the mail relay credentials and the database password. The configuration file with presets, the two maximums, reminder offsets, retention times and the code of conduct page is read at start (DD-38).
- A backup script on the VM dumps PostgreSQL every night and copies the encrypted dump to storage outside the VM. A restore from that copy is part of the operating procedure, and is tested.
- Left out of the diagram, because they are not decisive for the deployment: the code of conduct source and the AET monitoring host that reads the restricted metrics path.
- How new versions get onto the VM is out of scope (TEC-7). The deployment only needs to pull a versioned image or bundle and run `docker compose up`. Nothing on the VM talks to GitHub runners.

## 5. Subsystem decomposition

![Subsystem decomposition](docs/diagrams/03-subsystems.svg)

The server is one deployable with seven subsystems, each a larger module with its own package and its own tables. Subsystems talk to each other only through the interfaces in the table below, which are plain Java interfaces owned by the providing subsystem. An arrow in the diagram means "depends on"; the table names the interface behind each arrow. Left out of the diagram for readability: calls from every subsystem to Platform Services (`AuditLog`, `Notifier`, `Settings`) and to Identity (`Authentication`, `UserDirectory`), the Web API's calls to `PermissionCheck` in Access Management, Enforcement's read of `OrganizationCatalog`, the event subscriptions (`IdentityEvents`, `OrganizationEvents`, `ProvisioningEvents`), and GitHub's webhook calls into Provisioning.

| Subsystem | Responsibility | Provides | Requires | Owns (see class diagram) |
| --- | --- | --- | --- | --- |
| Web API | REST controllers and DTOs, the sign-in and callback endpoints, token cookies, CSRF | REST API | Authentication, PermissionCheck, UserDirectory, OrganizationCatalog, AccessWorkflow, ReconciliationTrigger, AuditLog | none |
| Identity | Sign-in, token validation, the platform admin role from the token, GitHub linking, notification preferences, placeholder users, offboarding and deleting users | Authentication, UserDirectory, IdentityEvents | AuditLog, Notifier, Settings, Keycloak (OIDC), GitHub (OAuth sign-in) | UserAccount, LinkedAccount, NotificationPreference |
| Organization Management | GitHub orgs, installation check, the org admins read from GitHub, org settings (enforcement mode, cleanup mode; after the MVP), projects, archive and delete, repo mapping, resources and their check switch, team setup and takeover, legacy exemptions | OrganizationCatalog, OrganizationEvents | Authentication, UserDirectory, IdentityEvents, ProvisioningCommands, ProvisioningEvents, AuditLog, Notifier | Project, Resource and its kinds, GitHubOrg, GitHubTeam, GitHubRepository, LegacyExemption |
| Access Management | Grants: requests and extensions with justification, approval and rejection, maintainer appointments and renewals, direct grants and their acceptance; code of conduct and acceptances; memberships of both roles; the permission checks; expiry, reminders and the maintainers' weekly digest; the org exit; retention | AccessWorkflow, PermissionCheck | Authentication, UserDirectory, IdentityEvents, OrganizationCatalog, OrganizationEvents, ProvisioningCommands, ProvisioningEvents, AuditLog, Notifier, Settings | Grant, ConductAcceptance, Membership |
| Provisioning | GitHub webhook endpoint with signature check, outbox and worker, retries, one connector per resource kind (GitHub team first, Slack channel and Keycloak group later), the GitHub and Slack gateways, the list of known installations | ProvisioningCommands, ProvisioningEvents | GitHub (REST), Slack (REST), later Keycloak (admin API) | ProvisioningTask |
| Enforcement | Reconciliation and bypass detection, re-queueing failed tasks once a day | ReconciliationTrigger | OrganizationCatalog, AccessWorkflow, UserDirectory, ProvisioningCommands, ProvisioningEvents, AuditLog, Notifier | ReconciliationRun, ReconciliationFinding |
| Platform Services | Audit log and its search, notification channels, the settings from the configuration file, job runner with advisory locks and run records | AuditLog, Notifier, Settings | Mail relay | AuditEvent |

`ProvisioningEvents` carries the results of provisioning (a resource was provisioned, a removal failed), "GitHub changed" notices from webhooks and installation changes (created, deleted, suspended). Access Management, Enforcement and Organization Management subscribe to it, so Provisioning never calls back into them and the dependencies have no cycle.

`IdentityEvents` carries "GitHub account linked", "user offboarded" and "user deleted". `OrganizationEvents` carries "project archived" and "project deleted". The subscribers handle them in the publishing transaction, so for example a deleted project and its revoked memberships commit together.

Three details keep the graph acyclic:

- Access Management owns the role data, because maintainers are memberships (DD-3), and with it `PermissionService`. The Web API and the jobs call `PermissionCheck` before they call Organization Management, which never calls Access Management. Org admins come from `OrganizationCatalog`, which reads the owners of each GitHub org through Provisioning; the platform admin role is not data, it comes from the token through `Authentication`.
- Provisioning does not call Organization Management. Each `ProvisioningTask` carries what it needs (GitHub org login, installation ID, resource reference, GitHub user ID and login). Organization Management registers an installation with Provisioning after verifying it (`ProvisioningCommands` includes `verifyInstallation` and `registerInstallation`), which is how the webhook endpoint knows the installations it may accept. Platform Services never calls another subsystem: `Notifier` receives the recipients' addresses from the caller, who gets them from `UserDirectory` with the preferences applied, and `AuditLog` receives the organization and project of an event from the caller.
- Identity calls neither Organization Management nor Access Management, and Organization Management does not call Access Management. What follows from their changes happens in the subscribers. On "user offboarded", Access Management ends the memberships of both roles and cancels the open grants. On "GitHub account linked", Access Management queues the team additions of the person's memberships that waited for a GitHub account. On "project archived", Access Management cancels the open grants and tells the requesters why; on "project deleted" it also ends the memberships.

Rules the code follows:

- The connectors and the GitHub and Slack gateways live inside Provisioning. Enforcement reads GitHub through them (`ProvisioningCommands` includes the read-only queries); only Identity talks to GitHub directly, for the sign-in that links a student's account. Domain code never imports a GitHub client class.
- Every state change that needs an effect in a connected system writes the change and its `ProvisioningTask` in one transaction.
- Authorization lives in one `PermissionService` inside Access Management (for example `canDecide(user, project)` and `canAppointMaintainer(user, project)`). Controllers and jobs call it; nothing checks roles inline. The platform admin role alone never passes a check that decides on access (ORG-7).
- A subsystem never reads another subsystem's tables. It calls the interface.

### Jobs

| Job | Owner | What it does | Default schedule |
| --- | --- | --- | --- |
| Provisioning worker | Provisioning | Takes due tasks (`FOR UPDATE SKIP LOCKED`), calls the connector, retries with backoff, marks `FAILED` after the retry limit and reports it to the maintainers of the project and the platform admins | continuous, short poll |
| Expiry | Access Management | Finds `ACTIVE` memberships of both roles with `endsAt` in the past, ends them with `EXPIRED` and queues the removals in the same transaction, including the org exit (section 8.3, DD-34); a project left with neither a maintainer nor an org admin is reported (section 8.5). Open extensions stay open (DD-37). In phase 2 it also cancels direct grants that wait for acceptance past their end date or the acceptance timeout (DD-43); they have nothing to remove, and the maintainer who granted them is told (section 8.7) | every hour and at startup |
| Reconciliation | Enforcement | Compares actual GitHub access with the expected state per org and reads the org owners (DD-31); puts `FAILED` tasks back in the queue once. In the MVP only the re-queueing runs | nightly, after a "GitHub changed" event, and on request |
| Reminder | Access Management | Mails before the end date of a membership of either role at the configured offsets, once per offset (MEM-4) | daily |
| Digest | Access Management | Mails each maintainer one list of the students of their projects whose access ends within the reminder window; org admins get it only for projects without a maintainer; nothing if the list is empty (DD-39, DD-44) | weekly |
| Retention | Access Management and Platform Services | Deletes request details one year after a user's last membership ended; deletes idle accounts through Identity (DD-28); Platform Services deletes audit events after the configured retention (DD-16), webhook deliveries after seven days and old job runs | daily |

Each job takes a PostgreSQL advisory lock through Platform Services, so two overlapping runs cannot both act, and records its run. Schedules are configuration, not requirements.

## 6. API design

### 6.1 Conventions

- REST over HTTPS, JSON, base path `/api`. The server generates an OpenAPI description, and the React client's API code is generated from it (DD-26).
- Authentication is the access-token cookie (the Keycloak JWT); every request that changes state also sends the CSRF token. `401` means not signed in, `403` means not allowed. An object the caller may not know about returns `404`, so IDs do not leak.
- Errors are `application/problem+json` (RFC 9457) with a stable `code` field the client can switch on.
- IDs are UUIDs. Lists take `page`, `size` and `sort` and return `items` and `total`.
- State changes are `POST` sub-resources (`approve`, `reject`, `withdraw`, `revoke`). Calling one in the wrong state returns `409` with the current state.
- Changes that take access away accept `preview=true`. The server then answers with the effects (for example the number of people who lose access) and changes nothing. The client shows them and repeats the call without `preview` (PRJ-2, PRJ-9, ORG-8).
- No version prefix: client and server are deployed together.
- Maintainer appointments take a TUM ID and an end date in the body (`POST`), because the person may not have signed in yet (DD-3). Renewals (`PUT`) take a new end date. Removals address the user by ID. Each of them stores an assigned grant (DD-30).
- **Who** column: **S** the signed-in user, for their own data; **M** a maintainer of that project, which includes the org admins of its org (ORG-4); **O** an org admin of that org, that is an owner of the GitHub org (DD-31); **P** a platform admin. Each role that may call is listed; a platform admin passes only where **P** is listed, unless they are also a maintainer of the project (ORG-7, DD-42). Org admins come after the MVP; until then **O** is nobody. "any" is any signed-in user, "public" needs no sign-in (ORG-1, PRJ-1).

### 6.2 Identity and session

| Method | Path | Who | Purpose |
| --- | --- | --- | --- |
| GET | `/login` | public | Starts the Keycloak sign-in; `returnTo` must be a path of the app itself. Outside `/api` |
| GET | `/login/callback` | public | Finishes the sign-in, sets the token cookies and redirects to `returnTo`. Outside `/api` |
| POST | `/api/session/refresh` | refresh cookie | Renews both cookies. The refresh cookie is limited to this path |
| DELETE | `/api/session` | any | Signs out: clears both cookies and returns the Keycloak end-session address |
| GET | `/api/me` | any | Profile, linked accounts, effective roles (platform admin from the token, maintainer memberships with end dates, the orgs where the person is an org admin), open steps (link GitHub, confirm picture, accept the rules for a direct grant) |
| POST | `/api/me/github/link` | any | Returns the GitHub authorization URL and sets the signed state cookie; GitHub's redirect goes to `GET /github/callback`, outside `/api`. `409` if a GitHub account is already linked (ACC-3) |
| PUT | `/api/me/picture-confirmation` | any | The student confirms that their GitHub picture shows their face |
| POST | `/api/me/slack/link` | any | Start the Slack link (phase 3) |
| GET, PUT | `/api/me/email-settings` | any | The person's notification preferences: which mails they get, for maintainers also the weekly digest (DD-44); error mails are always on (REQ-10, DD-39) |
| POST | `/api/me/deletion-request` | any | Asks the platform admins to delete the user; sends them a mail and writes an audit event (DD-40) |
| GET | `/api/platform-admins` | P | People whose last sign-in carried the role, with that sign-in's time (DD-29). Read only |
| GET | `/api/users` | P | Find users by name, TUM ID or GitHub login, with memberships, roles, last sign-in and idle-account deletion date |
| POST | `/api/users/{id}/offboard` | P | Ends all access of the person at once (ACC-7, DD-40); takes `preview`. `409` for yourself |
| DELETE | `/api/users/{id}` | P | Deletes the user after ending all access (ACC-8, DD-40); takes `preview`. `409` for yourself |

### 6.3 Organization Management

| Method | Path | Who | Purpose |
| --- | --- | --- | --- |
| GET | `/api/organizations` | public | GitHub orgs with their state and counts |
| POST | `/api/organizations` | P | Link a GitHub org by its login; it is usable once the installation is verified (after the MVP it starts in `DRY_RUN`) |
| GET | `/api/organizations/{id}` | public | Details; installation state and settings only for O, P |
| POST | `/api/organizations/{id}/verification` | P | Check that the GitHub App is installed, and read the org owners (DD-31) |
| PUT | `/api/organizations/{id}/enforcement` | O | Set the enforcement mode, `DRY_RUN` or `ENFORCING` (DD-8) |
| PUT | `/api/organizations/{id}/cleanup-mode` | O | Set `AUTOMATIC` or `MANUAL` (DD-34); takes `preview`, because after a switch to `AUTOMATIC` the next check removes the people on the cleanup list whom Lanyard managed |
| GET | `/api/organizations/{id}/admins` | O, P | The org admins: the owners of the GitHub org as read at the last check, with their Lanyard users where linked (DD-31). Read only; owners change on GitHub |
| GET | `/api/projects` | public | All projects; filter by `organization` and `q`. Each carries its maintainers' names and whether it is open for requests |
| GET | `/api/organizations/{id}/projects` | public | Projects of one org |
| POST | `/api/organizations/{id}/projects` | P | Create a project |
| GET | `/api/projects/{id}` | public | Project details with maintainer names |
| PUT | `/api/projects/{id}` | P | Name, description, archived (after the MVP; archiving cancels the open grants and tells the requesters, DD-35), Slack channel |
| PUT | `/api/projects/{id}/accepts-requests` | M | Switch requests on or off (REQ-1) |
| DELETE | `/api/projects/{id}` | P | Delete the project (DD-35); takes `preview` and `deleteTeams` |
| PUT | `/api/projects/{id}/repositories` | P | Replace the repo mapping; with `preview`, returns the people who lose access and the repos mapped in other projects (PRJ-2) |
| GET | `/api/projects/{id}/resources` | M, P | Resources with kind, teams, repositories, check switch and state |
| PUT | `/api/resources/{id}/reconcile` | O | Switch the access check of one resource on or off (PRJ-8, DD-33) |
| POST | `/api/projects/{id}/teams/preview` | P | Dry run of team creation or takeover; returns the diff |
| POST | `/api/projects/{id}/teams/apply` | P | Confirm the diff, or keep an existing team as a legacy team (DD-7); queues the changes that create or adopt the teams |
| GET | `/api/projects/{id}/maintainers` | M, P | Maintainers with TUM IDs and end dates, and the org admins of the org |
| POST | `/api/projects/{id}/maintainers` | O, P | Appoint a maintainer by TUM ID with an end date; stores an assigned grant and a maintainer membership (DD-30). A maintainer gets `403` |
| PUT | `/api/projects/{id}/maintainers/{userId}` | O, P | Renew with a new end date (an assigned `RENEW` grant); `403` for your own appointment |
| DELETE | `/api/projects/{id}/maintainers/{userId}` | O, P | End a maintainer membership |
| GET, POST | `/api/organizations/{id}/legacy-exemptions` | O (GET also P) | List or add exemptions for a team or a person, each with an end date and a reason |
| DELETE | `/api/legacy-exemptions/{id}` | O | End an exemption |

An archived project takes no new requests and no extensions, its open grants are cancelled and each requester gets a mail with the reason, and current members keep access until their end date. Its teams and repo mapping stay, so reconciliation keeps protecting the repositories. Switching requests off is lighter: nobody can send a new request, but open requests stay open and can still be decided.

### 6.4 Access Management

| Method | Path | Who | Purpose |
| --- | --- | --- | --- |
| GET | `/api/conduct` | any | Current code of conduct and guidelines, each with its text, source URL (`conductSourceUrl`, `guidelinesSourceUrl`) and hash; `503` if unavailable and never fetched |
| GET | `/api/access-periods` | any | The presets and the maximum from the configuration (DD-38); the MVP has no presets and shows the 12 months |
| POST | `/api/projects/{id}/requests` | S | Request access: a requested grant for the role `DEVELOPER`, with an optional `justification` (REQ-7) and the hashes of the conduct text and guidelines the user saw. In the MVP there is no period; after it, either `duration` or `endDate` (exactly one, DD-6). `409` if a hash is stale, if the project is not open for requests, or if the user already has an open grant or a pending or active developer membership in the project; `422` if the date is not in the allowed range |
| GET | `/api/me/requests` | S | Own requests and extensions with status and rejection comment; never who decided (REQ-5) |
| GET | `/api/me/memberships` | S | Own current and past memberships of both roles with end dates and the state of each resource, and the direct grants that wait for the person's acceptance |
| POST | `/api/grants/{id}/acceptance` | S | Accept the code of conduct and the guidelines for a direct grant, with the hashes of the texts the user saw (DD-10, DD-36). The membership is then created in `PROVISIONING`. `409` if a hash is stale or the grant does not wait for acceptance. Phase 2 |
| POST | `/api/memberships/{id}/extension-requests` | S | Ask for an extension (a requested `RENEW` grant): `duration` or a new `endDate` after the current one, an optional `justification`, plus the same hashes. `409` if the membership is not `ACTIVE`, the project is archived or a grant is already open; `422` if the resulting end is beyond the cap (DD-6) |
| POST | `/api/requests/{id}/withdraw` | S | Withdraw an open request (REQ-8, phase 2) |
| GET | `/api/projects/{id}/requests` | M, P | Requests of the project, filter by `status`. Each carries the justification, the GitHub picture address, the requester's memberships in other projects: project, status and dates, no audit details (OVW-4), and, if the requester was offboarded before, the date of that offboarding (DD-40) |
| POST | `/api/requests/{id}/approve` | M | Approve; body must set `pictureConfirmed` to true. After the MVP an optional `endDate` replaces the requested period; it must lie within the same cap as the request, `422` otherwise (REQ-3, DD-6). `403` for your own request. A late extension creates a new membership (DD-37) |
| POST | `/api/requests/{id}/reject` | M | Reject with a `comment`, which is required |
| GET | `/api/projects/{id}/grant-candidates` | M | Search the users who may be granted access directly: signed in, GitHub linked and a membership in any project before, and no open grant or pending or active developer membership in this project (REQ-9, DD-36). Phase 2 |
| POST | `/api/projects/{id}/memberships` | M | Direct grant: `userId`, either `duration` or `endDate`, and a `reason`. Stores an assigned grant that waits for the person's acceptance and mails the person; nothing goes to GitHub before the acceptance. `422` if the date is beyond the cap (REQ-9, DD-36). Phase 2 |
| POST | `/api/grants/{id}/cancel` | M | Cancel a direct grant that still waits for acceptance (OVW-3). Phase 2 |
| GET | `/api/projects/{id}/memberships` | M, P | Members of both roles; filter by `q` (TUM ID, GitHub login, name), `role`, `status`, `endsBefore`; waiting direct grants are listed too (OVW-1, OVW-2) |
| GET | `/api/organizations/{id}/memberships` | O, P | The same for every project of the org, filter also by `project`; a platform admin reads any org |
| POST | `/api/memberships/{id}/extend` | M | Extend directly with a new `endDate` and a `reason` (an assigned `RENEW` grant); `422` if it is beyond the cap counted from today (DD-36). Phase 2 |
| POST | `/api/memberships/{id}/revoke` | M, P | End a developer membership early, also while its invitation is still pending (OVW-3). Maintainer memberships end through `DELETE /api/projects/{id}/maintainers/{userId}` |
| GET | `/api/organizations/{id}/cleanup-list` | O, P | The `ORG_MEMBER_WITHOUT_PROJECT` findings of the latest run: the manual cleanup list (DD-34) |
| POST | `/api/organizations/{id}/cleanup-list/removals` | O | Remove the selected people from the GitHub org |

### 6.5 Enforcement, audit and operations

| Method | Path | Who | Purpose |
| --- | --- | --- | --- |
| GET | `/api/organizations/{id}/reconciliation-runs` | O, P | Run history |
| POST | `/api/organizations/{id}/reconciliation-runs` | O | Start a run now; body sets `dryRun`. A live run is refused with `409` while the org is in `DRY_RUN` mode |
| GET | `/api/reconciliation-runs/{id}/findings` | O, P | What the run found and did |
| GET | `/api/audit-events` | M, O, P | Search, filter and sort by `q`, `actor` (a person, Lanyard or a GitHub webhook), `affectedUser` (on whom), `organization`, `project`, `action`, `from` and `to`; `format=csv` or `json` exports the filtered list. M sees the events of their projects, O of their org, P all (OVW-5, DD-41) |
| GET | `/github/installed` | public | Where GitHub sends the org owner after installing the App; starts the verification and redirects to a page of the client. Outside `/api` |
| POST | `/webhooks/github` | GitHub | Signed webhook; outside `/api`, no cookie |
| GET | `/actuator/health/liveness`, `/actuator/health/readiness` | monitoring | Health; used by Compose inside the VM, not forwarded by the proxy |
| GET | `/actuator/prometheus` | monitoring | Metrics; forwarded by the proxy only to the AET monitoring host |

## 7. Data model

The data model implements the entities of REQUIREMENTS.md section 8. Its first diagram is drawn for the whole team and kept small on purpose. The second holds the technical records the server needs around it, the third what bypass detection adds after the MVP, and the fourth the enumerations. A class that another diagram references appears there collapsed, or with only the attributes that diagram adds; its other attributes are in the first diagram.

### 7.1 The data model

![Class diagram: Lanyard data model](docs/diagrams/04a-class-organizations.svg)

### 7.2 Provisioning, audit and notifications

![Class diagram: provisioning, audit and notifications](docs/diagrams/04b-class-access.svg)

### 7.3 Enforcement, after the MVP

![Class diagram: enforcement after the MVP](docs/diagrams/04c-class-enforcement.svg)

### 7.4 Enumerations

![Enumerations](docs/diagrams/04d-enumerations.svg)

The diagram holds 18 enumerations. Values marked as phase 2 or phase 3 come with those phases.

| Enumeration | Values |
| --- | --- |
| `AccountProvider` | `GITHUB`, `SLACK` (phase 3) |
| `ProjectRole` | `DEVELOPER`, `MAINTAINER` |
| `GrantType` | `NEW`, `RENEW` |
| `GrantOrigin` | `REQUESTED`, `ASSIGNED` |
| `GrantStatus` | `PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN` (phase 2), `CANCELLED` (phase 2) |
| `MembershipStatus` | `PROVISIONING`, `ACTIVE`, `ENDED` |
| `EndReason` | `EXPIRED`, `REVOKED`, `OFFBOARDED`, `INVITATION_EXPIRED`, `PROVISIONING_FAILED` |
| `NotificationChannel` | `EMAIL`, `SLACK` (phase 3) |
| `NotificationKind` | `NEW_REQUEST`, `REQUEST_DECIDED`, `ACCESS_ENDING`, `EXPIRING_MEMBERS_DIGEST`, `APPOINTMENT_ENDING`, `INVITATION_PENDING`, `NO_MAINTAINER`, `ERROR` (always sent) |
| `TaskType` | `ADD_MEMBER`, `REMOVE_MEMBER`, `CREATE_TEAM`, `DELETE_TEAM`, `SET_TEAM_REPO_ROLE`, `REMOVE_TEAM_REPO`, `REMOVE_FROM_ORG`, `CANCEL_INVITATION`, `REMOVE_COLLABORATOR`, `CANCEL_REPO_INVITATION` |
| `TaskStatus` | `PENDING`, `DONE`, `FAILED` |
| `ActorType` | `USER`, `SYSTEM`, `GITHUB_WEBHOOK` |
| `EnforcementMode` | `DRY_RUN`, `ENFORCING` |
| `CleanupMode` | `AUTOMATIC`, `MANUAL` |
| `SubjectType` | `TEAM`, `USER` |
| `RunStatus` | `RUNNING`, `COMPLETED`, `FAILED` |
| `FindingKind` | `UNMANAGED_COLLABORATOR`, `UNMANAGED_TEAM`, `OUTSIDE_COLLABORATOR`, `UNMANAGED_INVITATION`, `BASE_PERMISSION`, `TEAM_DRIFT`, `ORG_OWNER`, `ORG_MEMBER_WITHOUT_PROJECT` |
| `FindingAction` | `REMOVED`, `ADDED`, `REPORTED`, `EXEMPTED` |

### 7.5 Reading the model

- **Notation.** UML class notation: attribute types and multiplicities (`[0..1]` is optional), composition for parts that live and die with their whole (the diamond sits at the whole), generalization for the resource kinds, navigability arrows where only one side knows the other, and constraints in braces. The stereotype «configuration» marks settings and «rules» marks `RolePermissions`, which is no table but the fixed rules of who may do what. In the first diagram an enumeration attribute lists its values in parentheses; section 7.4 has the full lists. Primitive types are `String`, `Integer` and `Boolean`; data types are `Uuid`, `Timestamp`, `Date`, `Period` and `Json`.
- **Roles.** `RolePermissions` holds the four roles. A developer is in the developers team (Write) and requests access. A maintainer is in the maintainers team (Maintain) and approves or rejects the developer requests of the project. An org admin is an owner of the GitHub org; they act as maintainer in every project of the org and appoint its maintainers (DD-31). The platform admin, also called the Lanyard admin, holds the Keycloak role `lanyard-admin`; they add orgs and projects and appoint maintainers, and decide no request unless they are also a maintainer (DD-42). A higher role includes the lower ones, so a maintainer needs no developer membership in their own project. Only the platform admin and the org admins of the project's org decide an assigned grant for a maintainer; `PermissionService` checks this (section 5), and a test checks that a maintainer is refused.
- **Settings.** `AccessSettings` (presets, `maxDuration`, `maxAppointment`, reminder offsets, invitation timeout, `conductSourceUrl`, `guidelinesSourceUrl`) and `RetentionSettings` (audit retention, request details retention, idle-account deletion) are the values of the configuration file, read at start (DD-38). They are not tables. The MVP shows no presets: every developer request gets the duration `maxDuration`, counted from the day the person joins the developers team (DD-6). `acceptanceTimeout` joins `AccessSettings` with direct grants in phase 2 (DD-43).
- `UserAccount` is created at first sign-in, or, if someone appointed the person first, is a placeholder with only the TUM ID that the first sign-in claims (DD-3). `lastSignInAt` is empty until then. `offboardedAt` records the last offboarding and stays set; the person counts as offboarded while it is later than `lastSignInAt` (DD-40), and maintainers see it on new requests. `pictureConfirmedAt` records when the user confirmed their GitHub picture; Lanyard stores no picture. `lastSignInAt` also drives the deletion of idle accounts (DD-28). Not drawn: `createdAt` and the copy of the Keycloak role from the last sign-in, which is used only to list and mail platform admins and grants nothing (DD-29).
- `LinkedAccount` holds one account per provider (`GITHUB`, later `SLACK`): `externalId` (the numeric GitHub user ID), `username` (the login) and `linkedAt`. It is set once and never changed (ACC-3).
- `Grant` is one decision about a membership. `origin` says who started it: the person (`REQUESTED`: a developer's request or extension) or someone allowed to give it (`ASSIGNED`: the appointment or renewal of a maintainer, and in phase 2 a direct grant). `type` says whether it starts a membership (`NEW`) or extends one (`RENEW`). A requested grant starts `PENDING` and becomes `APPROVED` or `REJECTED`; a rejection needs a `rejectionComment`. An assigned grant is `APPROVED` when it is made. A grant says how long in one of two ways: a `duration`, a preset that counts from the day the person joins the team (in the MVP always `maxDuration`, 12 months), or a fixed end date `endsAt` (DD-6). `grantee` is the person, `decidedBy` the one who approved, rejected or assigned it. A requested grant is always for the role `DEVELOPER`.
- `ConductAcceptance` records when the person accepted which texts: the source URL and hash of the code of conduct and the hash of the guidelines, one set for all projects (DD-9, DD-10). Every grant for a developer membership has one: a request stores it when it is sent, a direct grant when the person accepts at their next sign-in (DD-36). The grants for maintainers have none.
- `Membership` is a person's time-limited role in a project: `DEVELOPER` or `MAINTAINER`. A person can hold several, also in the same project with different roles, but at most one active per project and role. A membership is created when its first grant is approved (a direct grant: when the person accepts) and points to all its grants, the first one and every renewal. It is `PROVISIONING` until the person is in the team of their role on GitHub, `ACTIVE` until it ends, and then `ENDED` with an `endReason`. `startsAt` is the day the person joined the team. `endsAt` is set when the grant is approved if the grant names an end date, and otherwise when the person joins the team, to `startsAt` plus the grant's `duration`. A membership is *pending* while it is `PROVISIONING`. The state of each resource is read from its provisioning tasks (DD-32).
- `GitHubOrg.orgAdmins` are the owners of the GitHub org who have a linked account in Lanyard. Lanyard reads them from GitHub and stores no appointment for them (DD-31). `installationId` is set once the GitHub App installation is verified (ORG-3).
- `Project → Resource` is the hierarchy. A project holds its description and `acceptsRequests`; the guidelines are the same for every project and come from the configuration (DD-9, ORG-5). It owns at most one resource of each kind: `GitHubResource` now, `SlackResource` in phase 3, `MonitoringResource` later. A `GitHubResource` lives in one `GitHubOrg`, and an org hosts many projects. It owns exactly two `GitHubTeam`s, one per role, and the mapped `GitHubRepository`s. `parentTeamId` names the project's parent team (for example `artemis` in `ls1intum`) when the two teams sit under one; the parent team holds no repository access, because child teams inherit the access of their parent. The developers team gets Write and the maintainers team Maintain on every mapped repository (PRJ-4); the roles are fixed. An external collaborators team (PRJ-7) would be one more team; it is not built.
- **Open for requests** is computed, not stored: the org's installation is verified, both teams are set up, the project has an active maintainer or an org admin, and `acceptsRequests` is on (REQ-1).
- **Associations across subsystems** (for example `Grant` to `UserAccount` and `Project`, or `ProvisioningTask` to `Membership`) are drawn as associations but implemented as ID columns, optionally with a database foreign key. A JPA relationship exists only inside one subsystem (section 5).
- `ProvisioningTask` is the outbox: `type`, `status` (`PENDING`, `DONE`, `FAILED`), attempts and next attempt, the last error, a JSON `payload` with everything the call needs, and a `dedupeKey` so that the same change is never queued twice while one is pending. It refers to its membership and resource where it has them. While a GitHub invitation it sent is pending, `githubInvitationId` holds its ID, so an unaccepted invitation can be cancelled (DD-21). `ADD_MEMBER` and `REMOVE_MEMBER` work on any resource through its connector; the other types are GitHub operations (team setup and deletion, repository roles, org removal, invitations, collaborator removal). All writes go through the outbox (DD-5), including team setup and the removals of a reconciliation run.
- `AuditEvent` is append-only (DD-41): time, actor type and actor, the person acted on (`affectedUser`), action, GitHub org and project, subject, `oldValue` and `newValue` for configuration changes, and details. `githubOrgId` and `projectId` are how org admins and maintainers see only their own events. `NotificationPreference` holds, per user, kind and channel, whether the user gets that message (DD-39); `ERROR` is always sent.
- **After the MVP** (section 7.3), bypass detection adds `enforcementMode` (default `DRY_RUN`, DD-8) and `cleanupMode` (default `AUTOMATIC`, DD-34) to `GitHubOrg` and the `reconcile` switch to `GitHubResource` (DD-33). `GitHubOrg.enforcementMode` decides whether a run removes anything; `ReconciliationRun.dryRun` records it. A finding has a kind, the repository and subject, an action and, where it concerns one, the GitHub resource. `LegacyExemption` names a team or a user, has an end date (`endsOn`) and a reason, and is skipped in the repository checks while it is active (LEG-1). It does not stop the removal from the org (DD-34).
- **Technical tables** outside the diagrams: `WebhookDelivery` and `KnownInstallation` (Provisioning); `ConductTextCache` with the latest fetched text and its fetch time (Access Management, DD-9; no older versions); a `ReminderLog` in Access Management that records which reminder went out; `JobRun` (Platform Services); and Flyway's history.

Constraints, enforced in the database as well as in code:

- `UserAccount`: `tumId` is unique.
- `LinkedAccount`: one per user and provider; provider and `externalId` together are unique (ACC-3).
- `Grant`: at most one `PENDING` grant per person and project. A requested grant is for the role `DEVELOPER` and has a `ConductAcceptance`. An assigned grant for a maintainer is decided by a platform admin or an org admin of the project's org, never by the grantee. A `NEW` grant for a developer has exactly one of `duration` (one of the presets) and `endsAt`; a `RENEW` grant and a grant for a maintainer always have `endsAt`, because an extension's preset is turned into a date when it is requested (DD-6). `endsAt` lies after the day of the decision, and not beyond the request day plus `maxDuration` for a developer, or the day of appointment or renewal plus `maxAppointment` for a maintainer. A `REJECTED` grant has a `rejectionComment`. A `RENEW` grant belongs to a membership of the same person and project.
- `Membership`: at most one membership per person, project and role is not `ENDED`; an `ACTIVE` membership has `endsAt`, and `endsAt > startsAt`; all its grants have the same grantee and project.
- `Project`: the name is unique; exactly one `GitHubResource`, with one team per role and at least one repository (PRJ-2).

### 7.6 Lifecycles

| Object | From | To | Trigger |
| --- | --- | --- | --- |
| `Grant` | start | `PENDING` | A person requests access or an extension |
| `Grant` | `PENDING` | `APPROVED` | A maintainer of the project or an org admin of its org approves, picture confirmed |
| `Grant` | `PENDING` | `REJECTED` | Rejected with a comment |
| `Grant` | start | `APPROVED` | Assigned: a maintainer appointed or renewed by a platform admin or an org admin; in phase 2 also a direct grant or direct extension |
| `Grant` | `PENDING` | `WITHDRAWN` | The person withdraws it (phase 2, REQ-8) |
| `Grant` | `PENDING`, or `APPROVED` and waiting for acceptance | `CANCELLED` | Project archived (the requester gets a mail with the reason) or deleted, person offboarded, the extended membership revoked, or a direct grant not accepted in time (phase 2, DD-43) |
| `Membership` | start | `PROVISIONING` | A `NEW` grant approved, a direct grant accepted, or a `RENEW` grant approved after the membership ended (DD-37); the additions are queued in the same transaction |
| `Membership` | `PROVISIONING` | `ACTIVE` | The person is in the team of their role; `startsAt` is set, and `endsAt` too if the grant names a `duration` |
| `Membership` | `PROVISIONING` | `ENDED` | Invitation not accepted in time (`INVITATION_EXPIRED`), GitHub refuses (`PROVISIONING_FAILED`), or revoked or offboarded; the pending invitation is cancelled |
| `Membership` | `ACTIVE` | `ACTIVE` | A `RENEW` grant approved; `endsAt` moves out |
| `Membership` | `ACTIVE` | `ENDED` | `endsAt` passed (`EXPIRED`), revoked (`REVOKED`) or offboarded (`OFFBOARDED`); the removals and the org exit are queued in the same transaction |

`APPROVED`, `REJECTED`, `WITHDRAWN` and `CANCELLED` are final for a grant, except that an approved direct grant can still be cancelled while it waits for acceptance; `ENDED` is final for a membership. An extension does not end when its membership ends (DD-37). Coming back means a new grant, which keeps the history simple and the audit log clear. `Membership.endReason` records why it ended; a membership ended because its project was deleted ends with `REVOKED` and is deleted with the project (DD-35). A user has no status: a placeholder has no `lastSignInAt` yet, and an offboarded person signs in again to come back (DD-40).

## 8. Key flows

### 8.1 Sign in and link GitHub

1. The React app asks `GET /api/me`. Public pages need no answer; on a page that needs a sign-in, a `401` makes the client open `/login?returnTo=<path>`.
2. The server redirects to Keycloak (authorization code flow with PKCE and `state`). The `state` and the PKCE verifier are kept in a short-lived signed cookie with `SameSite=Lax`, because Keycloak sends the browser back from another site and a `Strict` cookie would not arrive. After sign-in, Keycloak redirects to `/login/callback` with a code.
3. The server exchanges the code for tokens and reads the TUM ID, name, email and the platform admin role from the claims. It finds the `UserAccount` by TUM ID, which also claims a placeholder created by an appointment, or creates a new one (DD-3). It updates `lastSignInAt`, which also ends an offboarding while `offboardedAt` stays (DD-40), and the copy of the role (DD-29). It sets the access-token cookie (`SameSite=Strict`, all paths) and the refresh-token cookie (`SameSite=Strict`, path `/api/session`), and redirects to `returnTo`, which must be a path of the app itself.
4. The student starts the link; `POST /api/me/github/link` returns GitHub's authorization address and sets a signed cookie with `SameSite=Lax` that holds the `state`, the PKCE verifier and the user ID. The server asks for no repository scopes.
5. GitHub redirects the browser to `/github/callback` from another site, so the `Strict` token cookies are not sent. The server therefore identifies the user from the signed cookie of step 4, checks `state`, exchanges the code, reads the numeric GitHub user ID and login, stores them as the user's `LinkedAccount` and discards the GitHub token. If the person holds a maintainer membership that waits for a GitHub account, Access Management queues the addition to the maintainers team on "GitHub account linked" (section 8.5). If the account owns a linked GitHub org, the person is an org admin of it from now on (DD-31).
6. When the access token expires, the next call answers `401` with the code `token_expired`. The client calls `POST /api/session/refresh`, then repeats the call. If the refresh token has expired too, the client opens `/login`.
7. If a direct grant waits for the person (phase 2), `GET /api/me` lists its acceptance as an open step, and the client shows the code of conduct and the guidelines before anything else (section 8.7).

A GitHub account already linked to another user is rejected, which also stops two TUM accounts from sharing one GitHub account. A user who has a link cannot start another one (ACC-3).

### 8.2 Request, approval and provisioning

1. The student picks a project, may add a justification, and sends the hashes of the code of conduct and the guidelines they saw. In the MVP they choose no period, and the grant gets the `duration` of 12 months; after the MVP they choose a preset, stored as the grant's `duration`, or an end date, stored as its `endsAt` (REQ-2, DD-6). The server checks that GitHub is linked, the picture is confirmed, the project is open for requests, a date is in range and the hashes are current. It then stores a `Grant` (`REQUESTED`, `NEW`, `PENDING`) with its `ConductAcceptance` and mails the maintainers of the project (REQ-6). This holds for every org, also outside ls1intum (COC-3).
2. A maintainer of the project, an org admin of its org included, reviews the request. If the requester was offboarded before, the request shows it with the date (DD-40). The maintainer approves with `pictureConfirmed` set to true. After the MVP they may set an end date instead of the requested period, but only within the cap counted from the request day; a preset counts from the day the person joins the team (DD-6). Nobody decides their own request: a maintainer already has more than developer access in their project (REQ-3). The request is checked again: the org's installation must still be verified and the project's teams set up. In one transaction the server marks the grant `APPROVED`, creates a developer `Membership` in `PROVISIONING`, with the grant's `endsAt` if it names an end date, queues one `ADD_MEMBER` task for the developers team and one for each other resource of the project (DD-32), drops a still pending `REMOVE_FROM_ORG` task for the same person and org, and writes an `AuditEvent`.
3. The provisioning worker takes the due task and adds the student to the developers team. GitHub invites them to the org first if they are not yet a member.
4. When GitHub reports the membership as active, through a webhook or a later poll, the worker sets the membership `ACTIVE`, `startsAt` to now and, if the grant names a `duration`, `endsAt` to `startsAt` plus the duration (in the MVP 12 months); a fixed end date stays as it is (DD-6). The student gets a mail.
5. If the invitation is not accepted within 3 days (configurable), the membership ends with `INVITATION_EXPIRED`, the app cancels the pending GitHub invitation and the student can request again.

A rejection needs a comment. The student sees the comment, but not who decided, and can send a new request (REQ-3, REQ-5). From phase 2 on, the student can withdraw a pending request (REQ-8).

### 8.3 Expiry and bypass detection

**Expiry.** The expiry job runs at startup and every hour. It selects `ACTIVE` memberships of both roles whose `endsAt` has passed. For each one, in one transaction, it ends the membership with `EXPIRED`, queues the removal from the team of its role and from the other resources, and decides whether the person still needs the org. If they have no other pending or active membership in that org, of either role, the removal from the org is queued. After the MVP this depends on the org's cleanup mode: in `MANUAL` mode nothing is queued, and the next check lists the person for manual cleanup (DD-34, MEM-2). Org owners are never removed (GA-12). An active legacy exemption for the person does not stop the removal from the org; it only applies to the repository checks. Open extensions stay open (DD-37). The same run cancels direct grants that still wait for acceptance and are past their end date or the acceptance timeout (section 8.7). Because the state change and the tasks are written together, the next run does not select the membership again. If a new membership in the org is approved while the removal from the org is still pending, that transaction drops the pending task. The worker treats "already gone" as success. A failing call is retried with backoff; after the retry limit the task is `FAILED`, and the maintainers of the project and the platform admins are told. A daily job puts every `FAILED` task back in the queue once, whatever the enforcement mode, because these are Lanyard's own changes; after the MVP this is part of the nightly reconciliation. If it fails again, the report goes out again, every day until a person has fixed the cause (NFR Reliability). The app never works around the failure on its own.

**Reconciliation** (after the MVP). For each org with a verified installation the job loads the expected state, lists teams, collaborators, base permission and outside collaborators on GitHub, and compares. The expected developers team contains the developer memberships that are `PROVISIONING` with an accepted invitation or `ACTIVE`; the expected maintainers team contains the maintainer memberships in the same states. Org admins are owners and are expected in no team (DD-31). The expected org members are the owners and the people with a pending or active membership in the org. Subjects with a pending `ProvisioningTask` are skipped in that run, because GitHub and the database are expected to differ until the task is done; Lanyard's own changes cause webhooks, and this stops them from being "corrected". Event-triggered runs are debounced: a run starts only after a quiet period of a few minutes, and several events lead to one run. Every finding is recorded. Repository findings covered by an active legacy exemption, and findings about the teams of a GitHub resource whose check is off, are marked `EXEMPTED`; other access on the same repositories is handled as usual (DD-33). Legacy exemptions do not apply to `ORG_MEMBER_WITHOUT_PROJECT` (DD-34). When the org is in `DRY_RUN` mode or the run was started as a dry run, findings are only `REPORTED`. Otherwise the removal is queued as a task and an `AuditEvent` written. If GitHub cannot be read for an org, the run stops for that org, changes nothing and warns only the platform admins (NFR Failure handling). The job also reads the org's owners, the org admins (DD-31), and ends with a summary to the platform admins.

### 8.4 Extension

Extensions come after the MVP (MVP.md).

1. The student asks for an extension of an `ACTIVE` developer membership with a preset or a new end date, may add a justification, and accepts the code of conduct and the guidelines again. The server checks the hashes, that the project is not archived, that no grant is open and that the new end date is within the cap (DD-6). A preset is added to the current end date. It stores a `Grant` (`REQUESTED`, `RENEW`, `PENDING`) for the membership, with the resulting end date and its `ConductAcceptance`.
2. A maintainer approves with `pictureConfirmed` set to true, and may set another end date within the cap, or rejects with a comment. Nobody can approve an end date beyond the cap (DD-6). If the membership is still `ACTIVE`, in one transaction the grant becomes `APPROVED`, `endsAt` moves out and an `AuditEvent` is written. No GitHub call is needed, because the student is already in the team.
3. If the membership ended first, the grant stays open. Approving it creates a new membership in `PROVISIONING` with the approved end date, and the student is invited and added again as in section 8.2 (DD-37). If that end date has already passed, the maintainer must set a new one, again within the cap.
4. If the membership is revoked, the user offboarded or the project archived or deleted, the open grant becomes `CANCELLED`; approving it afterwards answers `409`. On archiving, the requester gets a mail with the reason (DD-35).

A maintainer can also extend a membership directly from the member list, or grant access to a known user without a request (section 8.7, DD-36). Both are audited with their reason.

### 8.5 Appointments

1. A platform admin, or an org admin of the project's org, appoints a maintainer by TUM ID with an end date at most `maxAppointment` ahead (DD-30). Maintainers cannot appoint maintainers. In one transaction Access Management stores an assigned `Grant` (`ASSIGNED`, `NEW`, `APPROVED`, decided by the appointer) and a `Membership` with the role `MAINTAINER` in `PROVISIONING`; Identity creates a placeholder user if needed (DD-3). In the MVP only the platform admin appoints, because org admins come later.
2. The addition to the project's maintainers team is queued in the same transaction, and the person is invited to the org if needed. Someone without a linked GitHub account is added when they link it (section 8.1). The membership is `ACTIVE` once the person is in the team.
3. Before the end date, the reminder job mails the person and those who can renew: the org admins of the org and the platform admins (MEM-4). Renewal is an assigned `RENEW` grant with a new end date, at most `maxAppointment` after the renewal day. Nobody renews their own appointment (`403`).
4. When the end date passes or the appointment is removed, the membership ends like any other (section 8.3): the removal from the maintainers team and, if needed, the org exit are queued in the same transaction. A developer membership the person holds in the same project stays.
5. If a project is left with neither an active maintainer nor an org admin, the platform admins are warned. The project is not open for requests until someone is appointed, and its open requests wait, because nobody may decide them (PRJ-5, REQ-1).

Org admins are not appointed in Lanyard. They are the owners of the GitHub org, read from GitHub (DD-31). A person who should become one asks the platform admin, and an existing owner makes them owner on GitHub.

### 8.6 Offboarding, deletion and the end of a project

- **Offboarding** (ACC-7). Identity sets `offboardedAt` and publishes "user offboarded". In the same transaction Access Management ends every membership of the person, of both roles (end reason `OFFBOARDED`), cancels the open grants and queues the removal from every team and org of the person, whatever the cleanup mode (DD-40). The user and the GitHub link stay. Offboarding is not a ban: from the next sign-in the person is no longer offboarded and may request access, and maintainers see the earlier offboarding with its date on the request. An org owner keeps their owner role, because Lanyard never changes owners (GA-12); the platform admin is told.
- **Deleting a user** (ACC-8). First everything that offboarding does. Then, on "user deleted", Access Management deletes the person's grants, acceptances and memberships, and Identity deletes the notification preferences, linked accounts and the user record. The queued tasks carry the GitHub ID and login, so the removals still run. Audit events keep their copies until the audit retention ends (DD-41). Someone who signs in again starts as a new user and can link a GitHub account again.
- **Archiving a project** (PRJ-9, after the MVP). Organization Management marks the project archived; on "project archived", Access Management cancels the open grants in the same transaction and mails each requester the reason (kind `REQUEST_DECIDED`, DD-44). Members keep access until their end dates (DD-35).
- **Deleting a project** (PRJ-9, after the MVP). The platform admin first calls with `preview` and sees the number of people who lose access, then confirms. Organization Management queues, if asked, `DELETE_TEAM` for both teams after the removals, and publishes "project deleted". Access Management then ends the memberships of both roles, cancels grants and invitations, queues the removals and decides the org exit. Last, the project is deleted with its resources, grants and memberships, all in the same transaction.

### 8.7 Direct grant and direct extension

Direct grants come with phase 2.

1. A maintainer of the project opens the grant dialog and searches the grant candidates: people who have signed in, linked GitHub and held a membership in any project before, and who have no open grant and no pending or active developer membership in this project (REQ-9). The maintainer chooses a preset or an end date within the cap, counted from today, and writes a reason.
2. In one transaction the server stores an assigned `Grant` (`ASSIGNED`, `NEW`, `APPROVED`) with the preset or the end date, and writes an `AuditEvent`. The person gets a mail that access waits for them (kind `REQUEST_DECIDED`, DD-44). Nothing is sent to GitHub yet. The member list shows the person as "Waiting for acceptance".
3. At the person's next sign-in, `GET /api/me` lists the acceptance as an open step (section 8.1). The client shows the code of conduct and the guidelines, and the person accepts them with the hashes of the texts they saw (`POST /api/grants/{id}/acceptance`, DD-10, COC-1). In one transaction the server stores the `ConductAcceptance` with the grant, creates the developer `Membership` in `PROVISIONING`, queues the `ADD_MEMBER` tasks, drops a still pending `REMOVE_FROM_ORG` task for the same person and org, and writes an `AuditEvent`.
4. From here on it is the flow of section 8.2, steps 3 to 5: the GitHub invitation goes out now.
5. While the grant waits, a maintainer can cancel it, and offboarding or deleting the project cancels it as well. It lapses at whichever comes first (DD-43): its end date passes, or the person has not accepted within the acceptance timeout, 30 days by default. The grant is then `CANCELLED`; nothing has to be removed on GitHub. The maintainer who made the grant gets a mail and can grant again. Archiving the project leaves a waiting grant as it is.

A direct extension (`POST /api/memberships/{id}/extend`) is an assigned `RENEW` grant: it moves the end date of an `ACTIVE` membership at once. The new date lies within the cap counted from the day of the extension, and the maintainer gives a reason. It needs no new acceptance, because the person accepted the rules for this membership.

## 9. GitHub integration

### 9.1 The GitHub App

[GITHUB_APP.md](GITHUB_APP.md) is the specification of the App: the registration settings, the permission and event list, how the server authenticates (App JWT, task-scoped installation tokens, student sign-in), the installation and verification steps, the webhook handling, the checks for access outside Lanyard, rate limits, key rotation, the checklist for the GitHub org owner, and a list of details to verify when registering. This section keeps only what the other parts of the design depend on.

- One GitHub App for all orgs, installed per org by the GitHub org owner on all repositories (DD-13). The in-app tutorial (ORG-6), written for the org owner, walks through it.
- An org is usable only after the installation was read with the App JWT and checked: right organization, not suspended, all repositories, all required permissions (ORG-3). The same check reads the org owners, who are the org admins (DD-31). After the MVP a new org starts in `DRY_RUN` (DD-8).
- The gateway queues calls per installation, runs a few at a time, serializes writes and backs off as GitHub's rate limit guidance says.
- The App needs three permissions: Members (organization, read and write), Administration (repository, read and write) and Metadata (repository, read). It asks for no account permission and cannot read or change code.

### 9.2 What the design needs from GitHub

| Need | Where it is specified |
| --- | --- |
| Create, adopt, fill and delete project teams, give them repository roles | GITHUB_APP.md section 6 |
| Invite a developer or maintainer to the org and the team, cancel an unaccepted invitation, remove from team and org | GITHUB_APP.md section 6 |
| Read the org owners, who are the org admins (DD-31) | GITHUB_APP.md section 8 |
| Read what could bypass Lanyard, including the org's base permission through the collaborator list | GITHUB_APP.md section 8 |
| React to changes on GitHub | GITHUB_APP.md section 7 |

Lanyard never changes organization-wide settings. The base permission is checked and reported to the org owner (GA-7).

### 9.3 Team takeover

1. The platform admin maps repos and names the project teams, or lets the app create them. The two teams can sit under a parent team of the project, which gets no repository access.
2. If a team does not exist, the app creates it.
3. If it exists, the app reads its members and repo links and shows a diff (`teams/preview`): who would be removed, which repo links would go, which roles would change.
4. The platform admin either confirms the takeover (`teams/apply`), or keeps the existing team as a legacy team with an exemption until a set date and lets the app create a new team next to it (DD-7). Only then does the app change anything. The audit log records the takeover.
5. From then on the teams are owned by the app. The developers team holds the developers, the maintainers team the maintainers; org admins are owners and need no team (DD-31). Manual changes on GitHub are found by reconciliation and undone, unless the team's check is off (DD-33).

### 9.4 Bypass detection

For each org with a verified installation, the reconciliation job builds the expected state from the database and compares it with GitHub:

| Finding | Source | Action |
| --- | --- | --- |
| `UNMANAGED_COLLABORATOR` | direct collaborators on a mapped repo | remove |
| `UNMANAGED_TEAM` | a team with access to a mapped repo that no project owns | remove the team's access to that repo |
| `OUTSIDE_COLLABORATOR` | an outside collaborator of the org who has access to a mapped repo | remove their access to the mapped repos only (their access to other repos of the org is not Lanyard's) |
| `UNMANAGED_INVITATION` | a pending invitation to a mapped repo, or an org invitation that Lanyard did not create | cancel the repo invitation; report the org invitation |
| `TEAM_DRIFT` | project team members or repo links that differ from the database | correct, in both directions |
| `BASE_PERMISSION` | a user who has access through no team and no direct grant, so through the base permission | report to the org owner (GITHUB_APP.md section 8) |
| `ORG_OWNER` | org owners, who are the org admins (DD-31) | report only |
| `ORG_MEMBER_WITHOUT_PROJECT` | an org member who is no owner and has no pending or active membership of either role in the org | remove if Lanyard managed them and the org uses automatic cleanup; otherwise report, which puts them on the manual cleanup list. Legacy exemptions do not apply here (DD-34) |

In the repository checks, active `LegacyExemption` entries and the teams of a GitHub resource whose check is off are skipped and recorded as `EXEMPTED`. A switched-off check exempts only those teams: direct and outside collaborators, other teams and invitations on the same repositories are found and removed as usual (DD-33). The org's enforcement mode (`DRY_RUN` until an org admin switches it, DD-8) or a dry-run flag on a manual run turns every removal into a `REPORTED` finding. Every removal is queued as a task, writes an `AuditEvent` and raises an alert to platform admins. A deleted project team is reported as `TEAM_DRIFT`. Owners are only reported: Lanyard reads them as the org admins and never changes them, whatever GITHUB_APP.md section 13, item 9 shows about what the App could do (GA-12).

## 10. Security

| Area | Design |
| --- | --- |
| Sign-in | OIDC authorization code flow with PKCE, server as confidential client. The access-token cookie (the Keycloak JWT) and the refresh-token cookie are `HttpOnly`, `Secure` and `SameSite=Strict`; the refresh cookie is limited to `/api/session`. The short-lived cookies that carry the sign-in and GitHub-link state use `SameSite=Lax`, because they must come back after a redirect from another site (section 8.1). The `returnTo` address of `/login` must be a path of the app itself. The server checks signature, issuer, audience and expiry on every request, reads the platform admin role from the token, and loads maintainer memberships from the database and org admins from the last read of the org owners. The client sends the CSRF token on every state-changing call. Logout clears both cookies and ends the Keycloak session. The access token lives only a few minutes (set in Keycloak), because a stolen token, or a platform admin role removed in Keycloak, stays valid until it expires; maintainer memberships are checked live, so their changes are immediate. |
| Authorization | `PermissionService` in Access Management, with checks at the service layer, for the four roles. Only a platform admin or an org admin of the project's org may appoint, renew or remove a maintainer; a test checks that a maintainer is refused. Integration tests cover every role against every endpoint in section 6. Students see only their own data and not who decided. A maintainer sees the requests, members and audit events of their projects, and the other memberships of people who applied to them (OVW-4). The platform admin role alone passes no check that decides on access (ORG-7). Destructive actions (deleting a project or a user, offboarding, switching cleanup to automatic) need a preview and a confirmation, and nobody can offboard or delete themselves. |
| GitHub credentials | Only the GitHub App key, client secret and webhook secret exist. No personal or admin account is used anywhere (NFR Credential hygiene). |
| Secrets | Secret files on the VM, mode 0400, owned by the service user. Rotation is a procedure: create the new key in GitHub, swap the file, restart, delete the old key. It runs whenever someone with access leaves the team. |
| Webhooks | HMAC signature checked on the raw body before parsing. Unknown or unsigned requests get 401 and no processing. |
| Pictures | Lanyard stores and serves none. The content security policy allows images only from Lanyard itself, from `avatars.githubusercontent.com` and, once Slack is linked, from Slack's image host. |
| Conduct text | The text of the public page is rendered with a sanitizer. The fetch has a timeout, a size limit and HTTPS only, and needs no credentials (DD-9). The guidelines page is fetched and rendered the same way. |
| Input and output | Bean Validation on every DTO, including length limits on justifications, comments and reasons; no entity is returned directly; the audit log never contains secrets. |
| Dependencies | The build fails on known vulnerable dependencies and a scheduled build checks for new ones (NFR Maintainability). |
| Personal data | Retention job (section 5). Request details go one year after the last membership, audit events after the configured retention, one year by default. The TUM-to-GitHub link and the user record are deleted after two years without sign-in once no membership is active or pending and the request details are gone (DD-28), or at once when a platform admin deletes the user (DD-40). |

## 11. Operations

- **Health:** the server exposes liveness and readiness checks; Compose uses them for restart policies and start order.
- **Metrics and alerts:** metrics go out on a path restricted to AET monitoring. Alerts fire on a task that is `FAILED` (to the maintainers of the project and the platform admins, again every day until it succeeds), on any bypass removal, on an expiry job that has not run for a day, on a GitHub App whose installation check fails, and on a connected system that cannot be reached (platform admins only).
- **Configuration:** presets, the two maximums, reminder offsets, retention times, the invitation timeout and the code of conduct page are in the configuration file and read at start (DD-38); a change needs a restart.
- **Logs:** structured, one line per event, without personal data beyond IDs.
- **Upgrade:** pull the new image, run `docker compose up`; Flyway migrates at start. Migrations are backward compatible for one version so a rollback is possible.
- **Single VM:** the VM is a single point of failure. Backups run every night, so at most one day of requests and approvals can be lost, and the target is to be running again within one working day. Recovery is restoring the latest dump on a new VM and starting the Compose project. Expiry catches up on its own after the restart.

## 12. Testing

| Level | What |
| --- | --- |
| Unit | Domain rules: end dates (a preset from joining the team, a fixed date as set) and caps, extensions also after expiry, direct grants waiting for acceptance, appointment rules (only platform admins and org admins appoint, nobody renews their own), the role ranking, org exit, state transitions, permission checks for all four roles |
| Integration | Spring Boot tests on PostgreSQL in a container: repositories, outbox processing, job selection queries, webhook signature |
| Contract | Every connector (the GitHub team now, Slack and Keycloak groups later) and the GitHub gateway against WireMock stubs, including rate limit, 404 on delete and pending invitations |
| Login | Keycloak container with a test realm and test users, one of them with the `lanyard-admin` role, so sign-in and role flows run without TUM accounts (NFR Testability) |
| End to end | Browser tests of the React client against a Docker Compose stack of server, database, Keycloak and the stubs, with a controllable clock for expiry and reminders |
| Accessibility | axe-core on every screen in light and dark mode, failing on any violation (WCAG 2.2 AA, NFR Accessibility) |
| Acceptance | A sandbox GitHub org and test App, run by hand before a release |

Tests never use real TUM accounts or real organizations.

## 13. Design review and open points

The decisions are DD-1 to DD-44. A consistency review on 2026-10-22 of requirements, design, GitHub App specification, layout and mockups led to these changes: role data moved to Identity (no dependency cycle), session refresh and the cookie rules of the GitHub callback (section 8.1), the enforcement mode of an org (DD-8), a cap on extensions (DD-6), cancelled requests, deletion of idle accounts (DD-28), the full list of outbox task types, reconciliation that skips subjects with open tasks, and the API tables completed for public reads, appointments, memberships per org and the installation page.

On 2026-11-04 the design was aligned with REQUIREMENTS.md of 2026-11-03, which merged the IT group's design, and with the class diagrams of the same day. Changed: DD-2, DD-3, DD-5 to DD-11, DD-16, DD-17, DD-24 and DD-26. New: DD-29 to DD-42 (platform admin role from Keycloak, appointments with end dates, resources and connectors, per-resource check, cleanup mode, archive and delete, direct grants, late extensions, configuration, notifications, offboarding and deletion, audit, the platform admin's limits). New API groups cover email settings, users, appointments with renewal, resources, cleanup and audit search; new flows are sections 8.5 and 8.6. The role data replaced `OrganizationAdmin` and `ProjectMaintainer` with `RoleGrant`, and the team classes with `Resource`.

On 2026-11-04 the owner decided the open design points and a few more questions. The design follows these decisions:

| Point | Decision | Where |
| --- | --- | --- |
| Offboarded users | May request access again. Offboarding ends access and is not a ban: the status is `ACTIVE` again at the next sign-in, `offboardedAt` stays, and maintainers see on the request that the person was offboarded, with the date | DD-40, 6.4, 8.1, 8.6 |
| One maximum or two | Two settings: `maxDuration` for access and `maxAppointment` for appointments of maintainers and org admins, 12 months each | DD-38 |
| Org admins on GitHub | Added automatically to the maintainers team of every project of their org for the length of their appointment, removed when it ends | DD-31; GITHUB_APP.md GA-10 |
| Code of conduct for direct grants | The person accepts the code of conduct and the guidelines at their next sign-in; access starts only then. The membership is `AWAITING_ACCEPTANCE` until then, and the acceptance belongs to it | DD-36, 6.4, 7.6, 8.7 |
| Presets per org | Global configuration only. The org settings screen shows them read-only with a note that the platform configuration sets them | DD-38 |
| Later end date by a maintainer | Dropped. Nobody approves a custom end date beyond the maximum, counted from the request day or the extension request day; a preset counts from the real start. This is stricter than the IT group's draft | DD-6, 6.4, 8.2, 8.4 |
| Check switch per resource | Exempts only that resource, the exempt team; all other unmanaged access on the same repositories is still found and removed | DD-33, 9.4; GITHUB_APP.md GA-16 |
| Code of conduct source | A public page on an AET website, configured as `conductSourceUrl` | DD-9, DD-38 |
| Reminders for maintainers | A weekly digest of the students of their projects whose access ends within the earliest reminder, with its own email setting. It goes to the maintainers of the project; org admins get it only for projects without a maintainer | DD-39, DD-44, section 5 (jobs) |
| Grants that are never accepted | A direct grant lapses after the acceptance timeout (30 days by default) or when its custom end date passes, whichever comes first; the maintainer is told and can grant again | DD-43, 7.6, 8.7 |
| Message kinds | The mail about a direct grant and the mail about a request cancelled by archiving use `REQUEST_DECIDED` | DD-44 |
| "Had access before" (REQ-9) | In any project: signed in, GitHub linked and a membership held before | DD-36, 8.7 |
| Archiving a project | Open requests and extension requests are cancelled and the people are told the reason; members keep access until their end date | DD-35, 8.6 |
| Copy of the platform admin role | Accepted | DD-29 |
| Org exit and legacy exemptions | An active exemption does not stop the removal from the org; exemptions only affect the repository checks | DD-34, 8.3, 9.4 |
| API client | Our own OpenAPI generator for React, modelled on the Angular one; `openapi-typescript` is dropped | DD-26; PROJECT_LAYOUT.md PL-1 |

The class diagrams of the same day followed these decisions. The decisions of 2026-11-26 below replace the rows on org admins on GitHub and on the state of a direct grant that waits for acceptance, and the two maximums now apply to developers and maintainers.

On 2026-11-26 the owner simplified the data model, because the first class diagram is the team's shared picture of Lanyard. The design follows these decisions:

| Point | Decision | Where |
| --- | --- | --- |
| Organization | Removed as a Lanyard entity; an organization is a GitHub concept. A project's `GitHubResource` lives in a `GitHubOrg`. The guidelines are one set for all projects of the enterprise, set in the configuration (changed on 2026-11-27; on 2026-11-26 they had moved to the project) | 7.5, DD-9, DD-32 |
| Requests, extensions and appointments | One `Grant` with `type` (`NEW`, `RENEW`), `origin` (`REQUESTED`, `ASSIGNED`) and `status` replaces `AccessRequest`, its subclasses and `RoleGrant` | 7.5, 7.6, 8.2 to 8.7 |
| Maintainers | Memberships with the role `MAINTAINER`. Appointed, renewed and removed by the platform admin and the org admins of the project's org, never by maintainers | DD-3, DD-30, 6.3, 8.5 |
| Org admins | The owners of the GitHub org, read from GitHub; no appointment and no end date in Lanyard, and no place in the maintainers teams. They act as maintainer in every project of the org | DD-31, 8.5, 9.4 |
| Role ranking | A higher role includes the lower ones: org admin, maintainer, developer. A person can hold several memberships, at most one active per project and role. Nobody decides their own request | 7.5, 8.2 |
| Duration in the MVP | No choice: a developer request gets the duration of 12 months, which counts from the day the person joins the developers team. After the MVP the presets come back and count from that day too; a custom end date is fixed. Confirmed on 2026-11-27 | DD-6, DD-38, 8.2 |
| Guidelines | One set for all projects of the enterprise: a public page set in the configuration (`guidelinesSourceUrl`) and handled like the code of conduct. Nobody edits it in Lanyard. Changed on 2026-11-27; the project guidelines of 2026-11-26 are gone | ORG-5, DD-9, DD-38 |
| Rejection | A required free-text comment instead of a reason from a fixed list | 6.4, 8.2 |
| Membership states | `PROVISIONING`, `ACTIVE`, `ENDED` with an end reason; a direct grant waits as an approved grant, not as a membership | 7.6, DD-36, DD-43 |
| Platform admin | Links orgs, creates and sets up projects, appoints maintainers | DD-42 |
| Diagrams | The first class diagram holds the domain model only. Provisioning, audit and notifications are in the second, what comes after the MVP in the third, the enumerations in the fourth | 7 |

Open items. These need an answer or a check:

- **Code of conduct page.** The owner provides the URL of the public AET page for `conductSourceUrl` (DD-9), and with it the format of the text. Until then the mockups show the ls1intum profile README as a placeholder for the "AET code of conduct". Needed before the request flow is built (slice 4 in PROJECT_LAYOUT.md).
- **GitHub details.** Nine small points of the GitHub App are not settled by GitHub's documentation, for example which permission the team repository call needs. They are listed in GITHUB_APP.md section 13 and are checked once, on the staging App.
- **Keycloak.** Whether AET Keycloak can deliver the role `lanyard-admin` in the access token, and which claims hold the TUM ID, name and email (open question in REQUIREMENTS.md section 9). The client also needs an audience for the access token and a short access-token lifetime. All are set with the Keycloak administrators before slice 1.
- **Org owners.** Whether the GitHub App may manage org owners (REQUIREMENTS.md section 9; GITHUB_APP.md section 13, item 9). Until verified on the staging App, owners are only reported.
- **IT group.** Whether nested groups are needed, that org admins are the GitHub org owners, and the agreement to the stricter maximum without a later date for maintainers (REQUIREMENTS.md sections 9 and 12, ITG_ABSTIMMUNG.md). On GitHub a project's teams can sit under a parent team (`GitHubResource.parentTeamId`); deeper nesting is not modelled.
- **Diagrams.** The `.apollon` files were generated with the Apollon library version that the VS Code extension release 5.4.0 is built from, and the SVGs were exported from that library. The four class diagrams were generated again on 2026-11-26 by a script in the same format. None of them has been opened in the VS Code extension itself. Opening them there is the first check.

Details left for the build, none of which changes the design:

- **Mail.** The relay host, the sender address and the credentials (DD-17), the default reminder offsets (DD-38), the weekday of the digest (DD-39) and the notification kind of the mail that tells a maintainer about a lapsed direct grant (DD-43).
- **Slack.** The scopes of the Slack app. Only phase 3 depends on it.
- **Name.** Whether "Lanyard" is free as a repo, GitHub org and domain name.
- **Entity mapping.** Single table or joined tables for the `Resource` kinds, decided with the first migration that needs it.

## 14. Risks

| Risk | Mitigation |
| --- | --- |
| The App is installed on all repositories and holds the Administration permission on them: if the key leaks, it could change settings of any repo in the org. | The code calls only the endpoints in GITHUB_APP.md section 6, and each call gets a token with only the permissions and repositories it needs (DD-20). The key sits in a secret file, is rotated whenever a person with access leaves, and is never used by a human. The org audit log is watched, and an alert fires on unexpected App activity. This risk is accepted (DD-13). |
| Org owners and org-level roles bypass any team model. Org admins are the owners and have full access with no end date in Lanyard (DD-31). | Owners are set by hand on GitHub and kept to a few people by process; Lanyard lists them on the org page and reports them in every check. |
| GitHub is unavailable or rate limits the App when memberships expire. | The outbox retries with backoff; the expiry job re-selects anything still due; an alert fires after the retry limit and the daily check reports it again until it is fixed. |
| A missed webhook leaves state stale. | Webhooks only speed things up. Reconciliation and polling are the source of truth. |
| One VM fails. | Backups outside the VM, tested restore, expiry catches up after restart. |
| A student changes their GitHub picture after approval. | Maintainers saw the old one. Accepted: the audit log shows who approved, and maintainers can revoke access. |
| Removing a person from the org (MEM-2) also removes access to repositories of the org that Lanyard does not manage. | Accepted by decision: access to an org is access through Lanyard. Orgs that keep unmanaged repositories can choose manual cleanup (ORG-8), and the org owner is told in the tutorial. A legacy exemption does not prevent the removal; it only affects the repository checks (DD-34). |
| Nobody renews an appointment, and a project is left without a maintainer. | Reminders go to everyone who can renew, and the platform admins are warned. Members keep their access; only new decisions wait. |
| A platform admin whose role was removed in Keycloak keeps it for a while. | It lasts until the access token expires, a few minutes. The role decides on no access anyway (ORG-7). |
| A check switched off for a resource hides changes to that team. | Only that team is exempt; all other access on the same repositories is still checked and removed (DD-33). Findings on the team are still recorded as `EXEMPTED`, and switching is audited with the old and new value. |
| A direct grant waits for a person who never signs in. | Nothing reaches GitHub before the acceptance. The member list shows "Waiting for acceptance", a maintainer can cancel it, and the acceptance timeout ends it (DD-43). |
| The server is not reachable from GitHub (firewall), so webhooks never arrive. | Polling and the nightly reconciliation cover it, with delays of minutes instead of seconds. The reachability is checked when the App is registered. |

## 15. Requirements coverage

All 52 requirements of REQUIREMENTS.md section 4, then the technology constraints and the non-functional requirements. Numbers are sections of this document.

| ID | Where it is designed |
| --- | --- |
| ORG-1 | 6.3 (public reads), 16 |
| ORG-2 | 6.3, 9.1, DD-42 |
| ORG-3 | 6.3 (verification), 9.1, DD-13, DD-19 |
| ORG-4 | 6.3 (org admins read from GitHub), 8.5, DD-3, DD-31 |
| ORG-5 | DD-9 (guidelines page), DD-38, 8.2, DD-10 |
| ORG-6 | 9.1, 16; GITHUB_APP.md section 11 |
| ORG-7 | 6.1, 8.1, 10, DD-3, DD-29, DD-42 |
| ORG-8 | 6.3, 6.4 (cleanup list), 8.3, DD-34 |
| PRJ-1 | 6.3, DD-42 |
| PRJ-2 | 6.3 (repositories with preview), 9.3, DD-13 |
| PRJ-3 | 9.3, DD-7, DD-22 |
| PRJ-4 | 7.5 (`RolePermissions`), 9.3, DD-31 |
| PRJ-5 | 6.3 (maintainers), 7.5, 8.5, DD-30, DD-42 |
| PRJ-6 | 8.3, 9.4, DD-8, DD-14 |
| PRJ-7 | 7.5 (reserved, not built) |
| PRJ-8 | 6.3, 8.3, 9.4, DD-33 (only the exempt team) |
| PRJ-9 | 6.3, 8.6, DD-35 (archiving cancels open requests and tells the requesters) |
| PRJ-10 | 5, 7.5, DD-32 |
| PRJ-11 | 5, DD-32 (a later connector) |
| ACC-1 | 8.1, DD-2 |
| ACC-2 | 6.2, 8.1, DD-4 |
| ACC-3 | 6.2, 7.5, 8.1, DD-40 |
| ACC-4 | 6.2 (picture confirmation), 8.2, DD-11 |
| ACC-5 | 6.2 (Slack link, phase 3), DD-11 |
| ACC-6 | DD-18, DD-32 |
| ACC-7 | 6.2, 8.1 (active again at the next sign-in), 8.6, DD-40 |
| ACC-8 | 6.2, 8.6, DD-40 |
| REQ-1 | 6.3 (requests switch), 7.5 (open for requests), 8.2 |
| REQ-2 | 6.4, DD-6 (no choice in the MVP), DD-38 (presets and maximum from the configuration only) |
| REQ-3 | 6.4 (approve within the cap, reject with a comment, offboarding flag), 8.2, DD-6, DD-11, DD-40 |
| REQ-4 | 8.2, DD-15, DD-21 |
| REQ-5 | 6.4 (own requests and memberships), 16 |
| REQ-6 | 5 (jobs, weekly digest), 8.2, 8.6, 8.7, DD-17, DD-39, DD-44 |
| REQ-7 | 6.4, 8.2 |
| REQ-8 | 6.4 (withdraw), 7.6 |
| REQ-9 | 6.4 (grant candidates, direct grant, acceptance), 7.6, 8.7, DD-36, DD-43 |
| REQ-10 | 6.2 (email settings, with the digest for maintainers), 16, DD-39, DD-44 |
| COC-1 | 6.4 (requests, extension requests, acceptance of a direct grant), 8.2, 8.4, 8.7, DD-10, DD-36 |
| COC-2 | DD-9, DD-38; the page URL is an open item (13) |
| COC-3 | 8.2 |
| COC-4 | 7.5, DD-10 |
| MEM-1 | 7.5, DD-6, DD-30 |
| MEM-2 | 8.3, DD-34 (legacy exemptions do not stop the org exit) |
| MEM-3 | 6.4 (extension requests, direct extension), 8.4, 8.7, DD-6, DD-37 |
| MEM-4 | 5 (jobs), 8.5, DD-30, DD-38, DD-39, DD-44 |
| MEM-5 | 6.5, DD-41 |
| LEG-1 | 6.3, 8.3, 9.4, DD-7, DD-8, DD-34 |
| OVW-1 | 6.4 (member lists) |
| OVW-2 | 6.4 (filters) |
| OVW-3 | 6.4 (revoke, cancel a direct grant that waits for acceptance) |
| OVW-4 | 6.4 (requests with other memberships) |
| OVW-5 | 6.5 (audit events), DD-41 |
| TEC-1 to TEC-10 | 4, 5, 12, 16, DD-1, DD-12, DD-24 to DD-27; TEC-7, TEC-9 and TEC-10 in PROJECT_LAYOUT.md |
| NFR | 10, 11, 12, 16, DD-16, DD-28, DD-32, DD-38 |

## 16. User interface

The screens are working mockups in [mockups](mockups/README.md): 26 pages for guests, developers, maintainers, org admins and platform admins, in light and dark mode and on a phone. They are built with React and `@tumaet/ui-react`, the library the client uses (DD-24), and follow the AET UI/UX guidelines, so the pages can become the first screens of the client. The mockup README lists every screen with its requirement IDs and the checks run on it, among them axe-core in both modes without violations.

| Role | Screen | Mockup | API (section 6) |
| --- | --- | --- | --- |
| Everyone | Landing page, projects, about | [index](mockups/index.html), [projects](mockups/projects.html), [about](mockups/about.html) | `GET /api/organizations`, `GET /api/projects` |
| Everyone | Overview of all screens | [overview](mockups/overview.html) | none |
| Developer | First sign-in, account setup | [home-new](mockups/home-new.html), [setup](mockups/setup.html) | `GET /api/me`, `POST /api/me/github/link`, `PUT /api/me/picture-confirmation` |
| Developer | Settings | [settings](mockups/settings.html) | `GET`, `PUT /api/me/email-settings` (for maintainers with the weekly digest), `POST /api/me/deletion-request` |
| Developer | Your access | [home](mockups/home.html) | `GET /api/me/memberships`, `GET /api/me/requests`, `extension-requests`, `withdraw`, `acceptance` of a direct grant |
| Developer | Projects, signed in | [projects-signed-in](mockups/projects-signed-in.html) | `GET /api/projects` with the user's own status |
| Developer | Request access | [request](mockups/request.html) | `GET /api/access-periods`, `GET /api/conduct`, `POST /api/projects/{id}/requests` with the hashes (DD-10) |
| Developer | Request status, rejected | [request-status](mockups/request-status.html), [request-rejected](mockups/request-rejected.html) | `GET /api/me/requests`, `withdraw` |
| Maintainer | Requests | [review](mockups/review.html) | `GET /api/projects/{id}/requests` with the other memberships and the offboarding flag, `approve` within the cap, `reject` with a comment |
| Maintainer | Members and maintainers | [members](mockups/members.html) | `GET /api/projects/{id}/memberships` (including "Waiting for acceptance"), `extend`, `revoke`, `grant-candidates` and direct grant, `GET` on `maintainers`; `POST`, `PUT`, `DELETE` on `maintainers` for org admins and platform admins (a mockup switch shows the org admin's view) |
| Maintainer | Project settings | [project-settings](mockups/project-settings.html) | `accepts-requests`, `GET /api/projects/{id}/resources`; archive and delete for platform admins |
| Org admin | Projects of the org | [org](mockups/org.html) | `GET /api/organizations/{id}/projects`, `GET /api/projects/{id}/maintainers`, `GET /api/organizations/{id}/admins` |
| Platform admin | New project | [project-new](mockups/project-new.html) | `POST /api/organizations/{id}/projects`, `repositories` with `preview`, `teams/preview`, `teams/apply`, `maintainers` |
| Org admin | Access checks | [enforcement](mockups/enforcement.html) | `enforcement`, `reconciliation-runs`, `findings`, `reconcile` (exempts only that team), `legacy-exemptions`, `cleanup-list` |
| Org admin | Audit log | [audit](mockups/audit.html) | `GET /api/audit-events` with filters and export |
| Org admin | Organization settings | [org-settings](mockups/org-settings.html) | `cleanup-mode`, `GET /api/access-periods` (presets read-only, set by the platform configuration); the guidelines come from the configuration (DD-9) |
| Platform admin | Organizations, add organization | [platform-orgs](mockups/platform-orgs.html), [add-org](mockups/add-org.html) | `POST /api/organizations`, `verification`, `GET /github/installed` |
| Platform admin | Organization admins | [org-admins](mockups/org-admins.html) | `GET /api/organizations/{id}/admins` (the owners read from GitHub) |
| Platform admin | Platform admins | [platform-admins](mockups/platform-admins.html) | `GET /api/platform-admins` |
| Platform admin | Users | [users](mockups/users.html) | `GET /api/users`, `offboard`, `DELETE /api/users/{id}` |
| Platform admin | Audit log | [audit-platform](mockups/audit-platform.html) | `GET /api/audit-events` across orgs |

Where the mockups and this design differ:

- The mockups follow the roles of 2026-11-26 since 2026-11-27: org admins are the GitHub owners without end dates, only org admins and platform admins appoint maintainers, platform admins set up projects, one set of AET guidelines, a required rejection comment, and the developers team. They still show the period picker in the request, which the MVP leaves out (DD-6).
- No mockup shows how a person accepts the code of conduct and the guidelines for a direct grant (section 8.7). The client shows it on "Your access", with the same texts and checkboxes as the rules step of `request.html`.
- The mockups show the ls1intum profile README as a placeholder for the AET code of conduct page, whose URL is still open (section 13).
