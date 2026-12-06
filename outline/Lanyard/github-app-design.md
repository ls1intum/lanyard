# Lanyard – GitHub App

The design record of the one GitHub App that Lanyard uses: the decisions `GA-1` to `GA-16`, the permissions and why, how the server authenticates, how installations, webhooks and access checks are meant to work, and the points to verify on the staging App. It refines the GitHub part of the [design](design.md) (section 9); requirement IDs refer to the [requirements](requirements.md). How to register, install and run the App is in the public admin guide, [GitHub App and organizations](https://docs.lanyard.aet.cit.tum.de/admin/github-app).

*History:* draft of 2026-11-26, with the owner's decisions of 2026-11-04 and 2026-11-26. Parts of it, such as the access checks of section 8, are not built yet.

Facts about GitHub come from GitHub's documentation, read on 2026-10-21 and checked again on 2026-11-04 (sources at the end). Things the documentation does not settle are marked **unverified** and collected in section 13. They need a quick check when the App is registered in the staging org.

In Lanyard's terms (REQUIREMENTS section 3), this App is the connector for the first resource kind, GitHub. Every project has one GitHub resource with two teams: the developers team, with Write on the mapped repositories, and the maintainers team, with Maintain (PRJ-4). The two teams can sit under a parent team of the project, which gets no repository access, because child teams inherit the access of their parent. The App also tells Lanyard who owns each org: the owners are the org admins (ORG-4). Later kinds, such as Slack channels and Keycloak groups, have their own connectors and do not change this App.

## 1. Decisions

| ID | Decision | Why |
| --- | --- | --- |
| GA-1 | One GitHub App does everything: manages orgs and teams, and signs students in to link their GitHub account. No separate OAuth App. | One registration, one set of credentials to protect. Students authorize the app without it asking for any account permission, so it can only read who they are. |
| GA-2 | The App is owned by a new AET platform organization with at least two owners, never by a personal account. | A personal account can leave or be compromised. With two owners the App stays manageable when one of them is away. |
| GA-3 | Production and staging are two separate Apps with separate keys, owned by the same organization. | Tests never touch the real organizations (NFR Testability). |
| GA-4 | The App asks for the smallest permission set that covers the requirements: Members (organization, write), Administration (repository, write) and Metadata (repository, read). No account permissions. | Credential hygiene (NFR). |
| GA-5 | Every installation token is created for one task, with only the permissions and repositories that task needs. Day-to-day tokens never carry repository administration. | Least privilege: the permission with the widest reach (Administration) is only issued for the few operations that need it. |
| GA-6 | New members are invited through the invitation endpoint with their GitHub user ID and the team ID. Lanyard stores the invitation ID on the provisioning task. | Cancelling an unaccepted invitation (section 6) needs that ID. The team membership call does not return one. |
| GA-7 | Lanyard never sets organization-wide settings such as the base permission. It checks them and tells the org owner. | Changing them needs a permission that is far too broad for the App. |
| GA-8 | The App can be installed on any account, and the server ignores every installation it does not know. | Our organizations differ from the App's owner, so "only this account" does not work. |
| GA-9 | Lanyard changes GitHub only through the GitHub team connector. Its three operations are those of every connector: add a member, remove a member, list the members (PRJ-10). Org invitations, removal from the org, repository roles and the checks stay inside it. | A new resource kind is a new connector; the rest of Lanyard does not change. |
| GA-10 | Org admins are the owners of the GitHub org. Lanyard reads them (`GET /orgs/{org}/members?role=admin`) when it verifies the installation, every night and on `organization` webhooks, and matches them to users by their linked GitHub account. They are added to no project team: an owner already has full access to every repository of the org. Maintainers are memberships with the role `MAINTAINER` and are added to the maintainers team like developers to the developers team. Decided by the owner on 2026-11-26; it replaces the rule that put appointed org admins into every maintainers team. | GitHub requires owners in every org, and all projects of an org share them (DESIGN DD-31). A team membership for an owner would add nothing and would have to be kept in sync. |
| GA-11 | A person needs the GitHub org while they have a pending or active membership in it, of either role. When the last one ends, the org's cleanup mode decides: automatic removal (the default, and the only mode in the MVP) or the list for manual cleanup (ORG-8). Owners are never removed (GA-12). An active legacy exemption does not stop this; exemptions only affect the repository checks. The check reports every other org member; in automatic mode it removes those Lanyard managed before, others are only reported. | MEM-2 and ORG-8. A maintainer still needs the org after their last developer membership ends. An exemption is for repository access during the transition, not for org membership (DESIGN DD-34). |
| GA-12 | Lanyard never makes, changes or removes an org owner. It reads the owners as the org admins (GA-10) and reports them in the checks. Section 13 (item 9) still checks whether the App could change owners; the answer changes nothing in Lanyard, but it belongs in the security assessment of the App key. | Owners are a handful of people and change rarely. A mistake with an owner is the most expensive one, and an owner can undo everything Lanyard does. |
| GA-13 | A maintainer appointment made before the person has linked GitHub works in Lanyard at once. The GitHub side (invitation, maintainers team) follows when they link their account. | Appointments are made by TUM ID, possibly before the first sign-in (PRJ-5). GitHub needs the account ID. |
| GA-14 | Offboarding and deleting a user remove the person from every project team and every org that Lanyard manages, whatever the cleanup mode, and cancel their pending invitations. Each task carries the GitHub user ID and login, so it still runs after the user record is gone. | All access is revoked at once (ACC-7, ACC-8). |
| GA-15 | Proposed: when a project is deleted and the platform admin keeps its teams, Lanyard empties them and also removes their repository roles. Otherwise it deletes them. | Deleting revokes all access (PRJ-9). A kept team with roles that nobody manages would be a way around Lanyard, and after the deletion its repositories may no longer be checked. DESIGN section 8 does not say yet what happens to the roles of kept teams. |
| GA-16 | Switching the check off for a GitHub resource (PRJ-8) exempts only that resource, the project's two teams. Lanyard ignores those teams and their members: it does not correct their members or repository roles and does not report them as unmanaged; what it sees there is recorded as exempted. Any other unmanaged access on the same repositories (direct and outside collaborators, other teams, invitations) is still found and removed. Lanyard still adds and removes the people whose access it grants. Decided by the owner on 2026-11-04 (DESIGN DD-33). | PRJ-8 names a service account or bot team as the example. Exempting the whole repositories would open a way around Lanyard for everyone else. The findings on the team stay visible. |

GA-9 to GA-16 are new on 2026-11-04. The owner decided GA-16 on 2026-11-04 and GA-10 and GA-12 on 2026-11-26; the others wait for the owner's review.

## 2. Registration sheet

Enter these when registering the App. `<host>` is the public hostname of the Lanyard proxy. The staging App uses the staging host and the name suffix `-staging`.

| Setting | Value | Notes |
| --- | --- | --- |
| Owner | A new AET platform organization with at least two owners | GA-2. Give a second person the "App manager" role so that the app can be managed without ownership. |
| GitHub App name | `lanyard-aet` (staging: `lanyard-aet-staging`) | Up to 34 characters, unique across GitHub. The name appears as `lanyard-aet[bot]` in each org's audit log, which makes its actions easy to filter. |
| Description | "Gives students time-limited access to AET projects. Managed by the AET team at TUM." | Shown to the org owner when installing. |
| Homepage URL | `https://<host>/about` | The About page of the client |
| Callback URL | `https://<host>/github/callback` | For linking a student's GitHub account. One URL only (GitHub allows up to 10). |
| Expire user authorization tokens | On | GitHub strongly recommends it. Lanyard throws the token away right after use anyway. |
| Request user authorization during installation | Off | If on, GitHub does not allow a Setup URL. The org owner who installs the App may not have a Lanyard account. |
| Enable device flow | Off | |
| Setup URL | `https://<host>/github/installed` | Where GitHub sends the org owner after installing. The server handles it (outside `/api`), starts the verification and redirects to a page of the client. |
| Redirect on update | On | GitHub sends the owner to the Setup URL again when repositories are added or removed. |
| Webhook active | On | |
| Webhook URL | `https://<host>/webhooks/github` | |
| Webhook secret | A random value of at least 32 bytes | Stored as a secret file on the VM. Rotation: section 10. |
| SSL verification | On | |
| Permissions | See section 3 | |
| Subscribe to events | See section 3 | |
| Where can this GitHub App be installed? | Any account | GA-8. |

After registering: generate one private key, store it as a secret file, and note the client ID, the numeric App ID and the App slug. Create the client secret for the user authorization flow and store it the same way.

## 3. Permissions and events

### Permissions

| Permission | Level | Needed for |
| --- | --- | --- |
| Organization: Members | Read and write | Create, edit and delete teams; add and remove team members; invite to and remove from the org; list and cancel invitations, including failed ones; list members, owners and outside collaborators; read team members, invitations and repositories. Also the events `organization`, `membership`, `team` and `member` |
| Repository: Administration | Read and write | Give a team a role on a repository and remove it again (see section 13, item 1); list the teams of a repository; remove repository collaborators; list and cancel repository invitations |
| Repository: Metadata | Read | List repositories and their collaborators. Also the `repository` event |
| Account permissions | None | Students only authorize the App to read their user ID and login |

Not requested, on purpose: repository contents, pull requests, issues, workflows, secrets, organization administration, organization plan and anything under account permissions. The App cannot read or change code.

Resources and connectors, maintainer appointments and their end, reading the org owners, the org cleanup mode, offboarding and deletion need no further permission: they use the calls of section 6, which these three cover.

### Events

| Event | Needs | Used for |
| --- | --- | --- |
| `installation` | always sent | Created, deleted, suspended, unsuspended, new permissions accepted |
| `installation_repositories` | always sent | Repositories added to or removed from the installation |
| `organization` | Members: read | Member added, removed or invited; org renamed. "Member added" fires when an invitation is accepted |
| `membership` | Members: read | A user was added to or removed from a team |
| `team` | Members: read | Team created, edited or deleted; repository added to or removed from a team |
| `member` | Members: read | A repository collaborator was added, edited or removed |
| `repository` | Metadata: read | Renamed, deleted, transferred, archived |
| `github_app_authorization` | always sent | A student revoked the authorization. Nothing to do; the link stays (ACC-3) |

## 4. Authentication

### As the App

The server signs a JWT with RS256 using the private key. The `iss` claim is the client ID, `iat` is 60 seconds in the past and `exp` is no more than 10 minutes ahead. The JWT is only used for calls about the App itself: reading an installation, creating installation tokens, and webhook deliveries. The server keeps its clock in sync with NTP.

### As an installation: task-scoped tokens (GA-5)

`POST /app/installations/{id}/access_tokens` returns a token that lasts one hour. The request can limit the token to named permissions and to at most 500 repositories, and GitHub never grants more than the installation has. Lanyard creates a token per task type and caches it only until shortly before it expires:

| Task | Permissions in the token | Repositories |
| --- | --- | --- |
| Membership changes (invite, add to or remove from a team, cancel an invitation, remove from the org), for developers and maintainers | Members: write | none needed |
| Team setup (create or adopt teams, map repositories) | Members: write, Administration: write | the repositories being mapped |
| Project deletion (empty or delete the teams, remove their repository roles) | Members: write, Administration: write | the project's repositories |
| Reconciliation reads (checks) | Members: read, Administration: read, Metadata: read | all |
| Reconciliation removals | Members: write, Administration: write | the repositories being fixed |
| Installation verification, webhook deliveries | none (uses the JWT) | none |

The tokens never go into logs, the database or the audit log.

### As a student: linking GitHub

1. The server redirects to `https://github.com/login/oauth/authorize` with the client ID, the callback URL, a random `state` bound to the browser and to the signed-in Lanyard user by a signed cookie with `SameSite=Lax`, a PKCE challenge (S256), `allow_signup=false` and `prompt=select_account`. The account picker lets the student choose the right account on purpose, because the link is permanent.
2. GitHub redirects to `/github/callback`. This request comes from another site, so the `SameSite=Strict` token cookies are not sent; the server identifies the user from the signed cookie of step 1 and checks `state`.
3. The server exchanges the code at `https://github.com/login/oauth/access_token` with the client ID, the client secret and the PKCE verifier.
4. It calls `GET /user` with the user token and stores the numeric `id` and the `login` (ACC-2). If that GitHub account is already linked to another user, the link is refused. A link, once stored, is never replaced or removed; only deleting the whole user removes it (ACC-3, ACC-8).
5. It revokes the token with `DELETE /applications/{client_id}/token` (basic authentication with the client ID and the client secret) and forgets it.

User tokens carry only the permissions both the App and the student have, and the App has no account permissions, so the token can do nothing but identify the student. The consent screen should therefore show only the identity request (**unverified**: check the wording on the staging App).

## 5. Installation lifecycle

### Installing (ORG-2, ORG-3, ORG-6)

1. A platform admin links the GitHub org in Lanyard by its name. The server resolves the numeric org ID and stores it as a `GitHubOrg`. The org cannot be used until its installation is verified. After the MVP it starts in dry run (PRJ-6) and with automatic cleanup (ORG-8).
2. Lanyard shows the platform admin the installation link `https://github.com/apps/lanyard-aet/installations/new` and the step-by-step tutorial for the GitHub org owner (ORG-6; its checklist is section 11). The platform admin sends both to the owner, or follows them if they are the owner. The owner needs no Lanyard account. If the person who opens the link is not an owner, GitHub sends a request to the owners by email. (Preselecting the org with a `target_id` parameter is **unverified**.)
3. After installing, GitHub redirects the owner to the Setup URL `/github/installed?installation_id=…`. That page needs no sign-in. It shows "Installation received. Lanyard is checking it." and starts the verification. It grants nothing: the `installation_id` in the address could be made up by anyone.
4. Verification calls `GET /app/installations/{id}` with the JWT and checks:
   - the account is the linked GitHub org, by numeric ID, and the target type is `Organization`;
   - the installation is not suspended;
   - `repository_selection` is `all` (DESIGN section 9);
   - the granted permissions include every permission in section 3.
5. All checks pass: the server stores the installation ID, and the org can be used. It reads the org owners, who are the org admins (GA-10). Otherwise the org stays unusable and the tutorial shows which check failed: wrong organization, missing permission, or only some repositories selected. The org stays in dry run until an org admin switches enforcement on.

The `installation` webhook does the same check, so verification still happens if the owner closes the browser before the Setup URL loads. An installation whose account matches no linked GitHub org is ignored and logged.

### Afterwards

| Event | Lanyard does |
| --- | --- |
| `installation` deleted | Org unusable, queued tasks pause, alert to platform admins and org admins. Memberships keep their end dates; removal tasks retry once an installation exists again |
| `installation` suspended or unsuspended | Same as deleted, then usable again after a new verification |
| `installation` new permissions accepted | Run verification again and update the stored permissions |
| `installation_repositories` added or removed | Refresh the repository list. Mapped repositories that disappeared are reported to the org admins |
| Permission set changes in a new Lanyard release | The new App version asks the owners to approve the extra permissions. Until they do, GitHub keeps the old ones and verification shows the gap |

## 6. Operations

All calls use the REST API. "Idempotent" means a repeat or a missing target counts as success. List calls follow pagination to the end.

### The GitHub team connector (GA-9)

| Connector operation (PRJ-10) | GitHub calls |
| --- | --- |
| Add a member | In the org: add to the team. Not in the org: invite to the org with the team (GA-6) |
| Remove a member | Remove from the team, or cancel the invitation while it is still pending. Leaving the org is a separate step (GA-11) |
| List the members | The team's members and its pending invitations |

The repository roles of the teams and the checks of section 8 are specific to GitHub and stay inside this connector.

### Calls

| Use case | Calls | Notes |
| --- | --- | --- |
| Resolve the org | `GET /orgs/{login}` without authentication | Reads the numeric ID and verifies that the login exists. No installation exists yet, so this uses the public API; it happens once per org, far below the unauthenticated limit |
| Create a project team | `POST /orgs/{org}/teams` with `name`, `privacy` and `description` | Both teams `privacy: closed` (visible; DESIGN section 2): every org member can see all members anyway. Slug conflict with an existing team means adopt, not create |
| Adopt a team | `GET /orgs/{org}/teams/{slug}`, `…/members`, `…/invitations`, `…/repos` | Builds the takeover diff (PRJ-3, DESIGN section 9). Changes nothing until the platform admin confirms |
| Give a team a repository role | `PUT /orgs/{org}/teams/{slug}/repos/{owner}/{repo}` with `permission` `push` (developers team) or `maintain` (maintainers team) | Idempotent. Unmapping uses `DELETE` on the same path |
| Add a person who is not in the org | `POST /orgs/{org}/invitations` with `invitee_id` (the numeric GitHub ID), `role: direct_member` and `team_ids` | For a developer the developers team, for a maintainer the maintainers team. Org admins are owners and get no invitation (GA-10). For a direct grant the invitation goes out only after the person has accepted the code of conduct in Lanyard (DESIGN section 8.7); a grant that lapses before that never reaches GitHub (DESIGN DD-43). The response ID is stored. Acceptance puts the person in the teams. A `422` means spam detection or a quota; see section 9 |
| Add a person who is in the org | `GET /orgs/{org}/memberships/{login}` shows `state: active`, then `PUT /orgs/{org}/teams/{slug}/memberships/{login}` with `role: member` | Idempotent. The reply says `active` or `pending`. Never the team role `maintainer`, because a team maintainer could change the team on GitHub |
| Cancel an unaccepted invitation | `DELETE /orgs/{org}/invitations/{id}` | After Lanyard's invitation timeout (3 days by default, configurable; DESIGN section 8), on revoke, offboarding, deletion and project deletion. GitHub lets an invitation expire after 7 days, so the timeout stays below that |
| Find invitations that GitHub expired | `GET /orgs/{org}/failed_invitations` | Each entry has `failed_at` and `failed_reason`. A membership whose invitation failed ends as after the timeout |
| Remove a person from a project team | `DELETE /orgs/{org}/teams/{slug}/memberships/{login}` | Idempotent. Used when a membership of either role ends, by its end date, removal, offboarding or deletion |
| Remove a team's access to a repository | `DELETE /orgs/{org}/teams/{slug}/repos/{owner}/{repo}` | Used for `UNMANAGED_TEAM`, when a repository is unmapped, and for kept teams of a deleted project (GA-15) |
| Remove a direct or outside collaborator from a mapped repository | `DELETE /repos/{owner}/{repo}/collaborators/{user}` | `UNMANAGED_COLLABORATOR` and `OUTSIDE_COLLABORATOR`. Only the mapped repositories; the person's access to other repositories of the org is left alone. GitHub also deletes the person's own fork of that repository and cancels invitations they sent, so the dry run lists these removals first |
| Cancel a pending repository invitation | `DELETE /repos/{owner}/{repo}/invitations/{id}` | `UNMANAGED_INVITATION` |
| Remove a person from the org | `DELETE /orgs/{org}/members/{login}` | Removes them from every team and repository of the org. Only as GA-11 says: automatically when the last membership ends, from the check in automatic mode, or when an org admin removes people from the manual cleanup list (ORG-8). Always on offboarding and deletion (GA-14). Never for an org owner (GA-12). A new membership or appointment approved in the meantime drops a pending removal (DESIGN section 8) |
| Delete a project | Remove every member from both teams and cancel their invitations, then `DELETE /orgs/{org}/teams/{slug}` for both teams, or, if the platform admin keeps them, remove their repository roles | PRJ-9 and GA-15. Archiving a project changes nothing on GitHub: members keep access until their end dates |

The invitation has to be created by the App itself, so membership changes never go through a person's credentials.

## 7. Webhooks

### Receiving

- The endpoint verifies `X-Hub-Signature-256` (HMAC-SHA256 of the raw body with the webhook secret) before parsing, with a constant-time comparison. Anything else gets `401`.
- It answers `2xx` within 10 seconds, which is GitHub's limit, so it only stores the delivery and returns. A worker processes it afterwards.
- `X-GitHub-Delivery` is the idempotency key. The server stores the IDs of the last seven days and ignores repeats. A redelivery keeps the same ID.
- The installation ID in the payload must belong to a known installation. Others are logged and dropped.
- Payloads over 25 MB are never delivered; none of our events come close.

### What each event does

| Event and action | Effect |
| --- | --- |
| `organization` member added | A person accepted the invitation. Wake the provisioning worker; a membership waiting for its invitation can become active (DESIGN section 8) |
| `organization` member removed or invited | Record "GitHub changed". A reconciliation for that org follows after a quiet period of a few minutes (DESIGN section 8) |
| `organization` renamed | Update the stored login. The org is known by its numeric ID |
| `membership` added or removed | Same as above for team membership. A removal that Lanyard did not cause is drift and gets corrected |
| `team` edited or deleted | A deleted project team is reported to the org admins and recreated on request. An edit is checked for drift |
| `team` repository added or removed | Check against the project mapping (`TEAM_DRIFT`, `UNMANAGED_TEAM`) |
| `member` added, edited or removed | A collaborator changed on a repository. Starts a reconciliation of that repository |
| `repository` renamed | Update the stored name of the mapped repository |
| `repository` deleted, transferred or archived | Remove the mapping and report it |

Every "GitHub changed" notice goes to the `ProvisioningEvents` interface (DESIGN section 5). Reconciliation also runs nightly, so a missed webhook costs time and nothing else. GitHub does not redeliver failed deliveries by itself. After an outage the server lists the App's recent deliveries (`GET /app/hook/deliveries`) and redelivers the failed ones (`POST /app/hook/deliveries/{delivery_id}/attempts`), both with the App JWT. Deliveries of the past 3 days can be redelivered; an admin can also do it in the App's settings.

## 8. Checks for access outside Lanyard (PRJ-6)

For each mapped repository the reconciliation job reads:

| Read | Call | Finds |
| --- | --- | --- |
| Teams with access | `GET /repos/{owner}/{repo}/teams` | `UNMANAGED_TEAM`: a team that is no resource of a project |
| Direct collaborators | `GET /repos/{owner}/{repo}/collaborators?affiliation=direct` | `UNMANAGED_COLLABORATOR` |
| Everyone with access | `GET /repos/{owner}/{repo}/collaborators?affiliation=all` | The list includes access through teams, the base permission and org ownership. A user who is in no team with access, is no direct collaborator and is no org owner has access through the organization's base permission. That is `BASE_PERMISSION` |
| Pending repository invitations | `GET /repos/{owner}/{repo}/invitations` | `UNMANAGED_INVITATION`: access that would start later, cancelled |

And for the organization:

| Read | Call | Finds |
| --- | --- | --- |
| Outside collaborators | `GET /orgs/{org}/outside_collaborators` | `OUTSIDE_COLLABORATOR`, only for those who have access to a mapped repository (checked against the collaborator lists above) |
| Owners | `GET /orgs/{org}/members?role=admin` | The org admins (GA-10); `ORG_OWNER`, reported only (GA-12) |
| Members | `GET /orgs/{org}/members` | `ORG_MEMBER_WITHOUT_PROJECT`: an org member who is no owner and has no pending or active membership in the org, of either role. With manual cleanup (ORG-8) these findings are the list where org admins remove people. With automatic cleanup the check removes those Lanyard managed before and reports the others (GA-11). Legacy exemptions do not apply here |
| Pending org invitations | `GET /orgs/{org}/invitations` | `UNMANAGED_INVITATION`: invitations that Lanyard did not create, reported only |
| Failed org invitations | `GET /orgs/{org}/failed_invitations` | Lanyard's invitations that GitHub expired (section 6) |
| Managed teams | `…/teams/{slug}/members`, `…/invitations` and `…/repos` | `TEAM_DRIFT` |

Reading the base permission through the collaborator list avoids needing a permission that could also change it (GA-7). The documentation does not say whether `GET /orgs/{org}` shows `default_repository_permission` to an installation token. If it does, the job can use it as a faster check.

Three settings change what the checks do. Every new org starts in dry run: all findings are only reported until an org admin switches enforcement on (PRJ-6). Active legacy exemptions are skipped in the repository checks, but not in the org member check (LEG-1, GA-11). A GitHub resource with the check switched off exempts only its own team; all other access on the same repositories is still checked (PRJ-8, GA-16).

What the checks cannot see: other GitHub Apps installed in the org, deploy keys, and access that an org owner holds. These are out of reach of this App. The org owner checklist in section 11 and the audit log filter for other apps cover them by process.

Removals use the same task-scoped tokens (section 4) and write an `AuditEvent` per removal.

## 9. Rate limits and quotas

| Limit | Value | What Lanyard does |
| --- | --- | --- |
| Primary, installation token | 5,000 requests per hour, growing with the number of repositories and organization users, at most 12,500 (15,000 for an organization on GitHub Enterprise Cloud) | A nightly check needs about three to five calls per repository plus a few per org, so even 100 repositories use well under the limit. The gateway counts `x-ratelimit-remaining` per installation and pauses at a low reserve |
| Secondary, concurrency | At most 100 concurrent requests | The gateway runs at most 4 at once per installation |
| Secondary, points | 900 points per minute for REST API endpoints; most writes cost 5 points, most reads 1 | Writes are serialized per installation with a short pause |
| Secondary, content creation | At most 80 content-generating requests per minute and 500 per hour | The same pause keeps a burst of approvals, for example at the start of a semester, below this |
| On `403` or `429` | Wait `retry-after` if present; otherwise until `x-ratelimit-reset` if the remaining count is 0; otherwise at least a minute; then back off exponentially | The task keeps its place in the outbox; after the retry limit it fails and alerts (DESIGN section 5) |
| Invitations | An owner may create 50 invitations per 24 hours, or 500 if the org is over a month old or on a paid plan | Applies to the first weeks of a new org and to the start of a semester. The worker spreads invitations out, keeps the rest queued for the next day and shows a notice to maintainers. **Unverified** whether the limit counts for an App |
| User token requests | 2,000 per hour for the App | Far above what linking needs |

## 10. Secrets and keys

| Secret | Where | Rotation |
| --- | --- | --- |
| Private key | Secret file on the VM, mode 0400, owned by the service user | An App can hold up to 25 keys and keys do not expire. Create a new key, deploy it, check that the server signs with it, delete the old key. Do this whenever a person with access leaves the team. GitHub recommends a key vault that can only sign; for the single VM this is a later hardening step, not a requirement |
| Webhook secret | Secret file | Change it in the App settings and on the server together. The server accepts the old and the new value for one hour |
| Client secret | Secret file | Create a second secret in the App settings, deploy it, delete the first |
| Installation tokens | Memory only | Expire after one hour |

If the private key is lost or leaked: generate a new key, deploy it, delete the old one. A leaked key allows an attacker to act as the App in every installed org. The org audit logs show actions by `lanyard-aet[bot]`; alert on any action that has no matching Lanyard audit event.

## 11. Checklist for the GitHub org owner

Shown in the installation tutorial (ORG-6), which the platform admin sends to the owner. The owner sets these once and needs no Lanyard account. Lanyard checks what it can (section 8) and reports the rest. Exact wording of the settings may differ in GitHub's current interface.

1. Install the App on **all repositories** and accept the listed permissions. If you are not an owner, GitHub sends your request to the owners.
2. Set the base permission for organization members to **no permission**. Otherwise every org member can read every repository (`BASE_PERMISSION`).
3. Do not let repository admins or members invite outside collaborators or create access that bypasses teams. Lanyard removes such access automatically, but each one is a finding.
4. Keep the number of organization owners small. Owners always have full access, and Lanyard can only report them.
5. Do not use team synchronization for the project teams. GitHub then refuses team changes through the API.
6. Approve permission updates for the App when GitHub asks. Until then the App keeps the old permissions.

The org starts in dry run: Lanyard reports access that bypasses it and removes nothing until an org admin switches enforcement on (PRJ-6).

## 12. Failure modes

| What happens | Effect | Response |
| --- | --- | --- |
| The installation was deleted or suspended | All calls for that org fail | Org unusable, alert, tasks wait. Ended memberships of both roles still get removed once the App is back |
| Permissions are missing after an update | Some calls return `403` | Verification shows the missing permission; the tutorial explains how to approve |
| GitHub is unreachable or rate limits | Tasks fail temporarily | Retry with backoff (section 9); alert after the retry limit, and every daily check reports it again until a person fixes the cause |
| The person's GitHub account was deleted or renamed | Invitation or team call fails; the login changed | The numeric ID is the key, the login is refreshed from it. A deleted account ends the membership with `PROVISIONING_FAILED` and a clear reason |
| A project team was deleted by hand | Team calls return `404` | Reported as drift; recreated on request with the same name |
| Team synchronization is set up for a project team | Team membership calls return `403` | Reported to the org admins; the checklist (section 11) asks the owner not to use it for project teams |
| GitHub expired an invitation (after 7 days) | The invitation is gone | Found among the failed invitations; the membership ends as after Lanyard's timeout |
| A person to be removed is an org owner | Lanyard does not act (GA-12) | Reported to the org admins and platform admins |
| The invitation limit is reached | `422` on invite | Tasks wait for the next day; maintainers see a notice |
| A webhook is lost | State is stale for a while | Redelivery (section 7), the nightly check and the polling worker catch up |
| The private key leaks | Anyone can act as the App | Section 10 |

## 13. To verify when registering the App

Do these against the staging App and a test org. Each one is small, and the design does not change if the answer is different. Since 2026-11-04 the documentation answers items 2, 5 and 7, so a short confirmation is enough for them. Item 9 is new.

1. **Team repository permission.** The documentation lists `PUT` and `DELETE /orgs/{org}/teams/{slug}/repos/{owner}/{repo}` under both Members (read) and Administration (write). Register with both and note which one GitHub enforces.
2. **Removing collaborators and repository invitations.** Documented: Administration (write) covers `DELETE /repos/{owner}/{repo}/collaborators/{user}` and `DELETE /repos/{owner}/{repo}/invitations/{id}`, and Administration (read) covers `GET /repos/{owner}/{repo}/invitations`. Confirm once.
3. **`GET /user` with a user token.** The permission list does not mention it. Confirm it works without any account permission and that the consent screen shows only the identity request.
4. **Installation link.** The documentation shows the plain link and a `state` parameter, but no `target_id`. Confirm whether `…/installations/new/permissions?target_id=<org id>` preselects the organization.
5. **Invitation lifetime.** Documented: an unaccepted invitation expires after 7 days and then shows up as a failed invitation. Confirm that the App sees it in `GET /orgs/{org}/failed_invitations`. The timeout of 3 days stays.
6. **Invitation quota for Apps.** The documentation states the 50 and 500 per day limits for org owners. Confirm whether they apply when the App creates the invitation.
7. **Webhook redelivery API.** Documented: `GET /app/hook/deliveries` and `POST /app/hook/deliveries/{delivery_id}/attempts` with the App JWT, for deliveries of the past 3 days. Confirm once.
8. **`default_repository_permission`.** The documentation says full org details need an owner and says nothing about Apps. Check whether an installation token sees the field on `GET /orgs/{org}`.
9. **Org owners.** Check whether the App, with Members (write), can make someone an owner (`POST /orgs/{org}/invitations` or `PUT /orgs/{org}/memberships/{username}` with `role: admin`), change an owner's role (`PUT /orgs/{org}/memberships/{username}`) or remove an owner (`DELETE /orgs/{org}/members/{username}`). Checked against the documentation on 2026-11-26: the permission list puts all three calls under Members (write) and allows installation tokens, and `role: admin` makes the person an owner; but the endpoint pages say that only an authenticated organization owner may create invitations or change roles, and they do not say how that applies to an App. Lanyard does not change owners either way (GA-12). The answer belongs in the security assessment: if the App can make owners, a leaked App key could too.

## Sources

- [Registering a GitHub App](https://docs.github.com/en/apps/creating-github-apps/registering-a-github-app/registering-a-github-app) and [choosing permissions for a GitHub App](https://docs.github.com/en/apps/creating-github-apps/registering-a-github-app/choosing-permissions-for-a-github-app)
- [Permissions required for GitHub Apps](https://docs.github.com/en/rest/authentication/permissions-required-for-github-apps)
- [Generating a JSON Web Token for a GitHub App](https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/generating-a-json-web-token-jwt-for-a-github-app)
- [Managing private keys for GitHub Apps](https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/managing-private-keys-for-github-apps)
- [Generating a user access token for a GitHub App](https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/generating-a-user-access-token-for-a-github-app) and [REST API for OAuth authorizations](https://docs.github.com/en/rest/apps/oauth-applications)
- [REST API for GitHub Apps](https://docs.github.com/en/rest/apps/apps) and [for GitHub App webhooks](https://docs.github.com/en/rest/apps/webhooks)
- [REST API for organization members](https://docs.github.com/en/rest/orgs/members), [organizations](https://docs.github.com/en/rest/orgs/orgs), [team members](https://docs.github.com/en/rest/teams/members) and [collaborators](https://docs.github.com/en/rest/collaborators/collaborators)
- [Inviting users to join your organization](https://docs.github.com/en/organizations/managing-membership-in-your-organization/inviting-users-to-join-your-organization)
- [Rate limits for the REST API](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api)
- [Webhook events and payloads](https://docs.github.com/en/webhooks/webhook-events-and-payloads), [best practices for using webhooks](https://docs.github.com/en/webhooks/using-webhooks/best-practices-for-using-webhooks), [handling failed webhook deliveries](https://docs.github.com/en/webhooks/using-webhooks/handling-failed-webhook-deliveries) and [redelivering webhooks](https://docs.github.com/en/webhooks/testing-and-troubleshooting-webhooks/redelivering-webhooks)
- [Sharing your GitHub App](https://docs.github.com/en/apps/sharing-github-apps/sharing-your-github-app) and [requesting a GitHub App from your organization owner](https://docs.github.com/en/apps/using-github-apps/requesting-a-github-app-from-your-organization-owner)
