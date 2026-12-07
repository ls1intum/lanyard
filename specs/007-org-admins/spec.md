# Feature Specification: Org Admins from GitHub Owners

**Feature Branch**: `007-org-admins`

**Created**: 2026-12-07

**Status**: Draft

**Input**: MVP.md, "Was in dieser Iteration bewusst fehlt", item 1; REQUIREMENTS.md ORG-4, PRJ-5, REQ-1, REQ-3; DESIGN.md DD-3, DD-30, DD-31, DD-42, sections 6.3, 7.5 and 8.5; GITHUB_APP.md GA-10, GA-12.

---

## Summary

The org admins of a GitHub org are its owners. Lanyard reads the owners from GitHub, matches them to Lanyard users by their linked GitHub account, and gives them the rights of a maintainer in every project of the org. They can also appoint, renew and remove the maintainers of the org's projects. Lanyard never makes, changes or removes an owner, and stores no appointment or end date for an org admin. If someone stops being an owner on GitHub, they stop being an org admin in Lanyard at the next read.

Later specs depend on this one: org admins switch enforcement on and manage exemptions (spec 010), and they see all members of their org (spec 009).

Out of scope: taking over existing teams with a diff (PRJ-3 takeover, DD-7), the cleanup mode (ORG-8), org settings beyond the read-only view, and mails to org admins (phase 2).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Owners become org admins (Priority: P1)

An owner of a linked GitHub org who has linked their GitHub account in Lanyard sees the org under "Your organizations" and has the rights of an org admin there.

**Why this priority**: ORG-4. Without it, every maintainer appointment and every decision has to go through the platform admins.

**Independent Test**: Make `owner1` an owner of `sandbox-org` on the staging App. Link their GitHub account in Lanyard and check `GET /api/me`.

**Acceptance Scenarios**:

1. **Given** an org whose installation was just verified, **Then** Lanyard has read its owners (`GET /orgs/{org}/members?role=admin`) and stored their GitHub IDs and logins.
2. **Given** an owner who has linked their GitHub account, **When** they call `GET /api/me`, **Then** the response lists the org under `orgAdminOf`.
3. **Given** an owner who has not signed in to Lanyard yet, **Then** `GET /api/organizations/{id}/admins` lists them by GitHub login, marked "not in Lanyard", and they gain rights as soon as they link the same GitHub account.
4. **Given** a person who is no longer an owner on GitHub, **When** the next owner read runs, **Then** they lose all org admin rights. A maintainer membership they hold separately stays.
5. **Given** an `organization` webhook (`member_added`, `member_removed`) for a known org, **Then** the owners are read again within a few minutes.

---

### User Story 2 — Org admins act as maintainers in every project of their org (Priority: P1)

An org admin can see and decide the requests of every project in their org, switch requests on and off, and see the project's details, exactly like a maintainer of that project.

**Why this priority**: ORG-4, REQ-3. DESIGN.md section 7.5: "A higher role includes the lower ones."

**Independent Test**: As `owner1`, approve a request in a `sandbox-org` project where `owner1` has no maintainer membership.

**Acceptance Scenarios**:

1. **Given** an org admin, **When** they open the requests of any project in their org, **Then** they see them and can approve or reject them.
2. **Given** an org admin, **Then** they cannot decide their own request (`403 own_request`).
3. **Given** a project with no active maintainer but at least one linked org admin, **Then** the project counts as having a decider: it can be open for requests (REQ-1), and "no maintainer" is not shown.
4. **Given** an org admin of `org-a`, **Then** they have no rights in projects of `org-b`.
5. **Given** an org admin, **When** they request developer access to a project of their own org, **Then** the request is refused (`409 already_has_access`), because an owner already has full access to every repo of the org (OD-701).

---

### User Story 3 — Org admins appoint, renew and remove maintainers (Priority: P1)

An org admin appoints maintainers in the projects of their org by TUM ID with an end date, renews them, and removes them. A maintainer still cannot appoint anyone, and nobody renews their own appointment.

**Why this priority**: PRJ-5, DD-30. This takes the routine appointments off the platform admins.

**Independent Test**: As `owner1`, appoint `maintainer2` in a `sandbox-org` project, renew the appointment, then remove it.

**Acceptance Scenarios**:

1. **Given** an org admin, **When** they `POST /api/projects/{id}/maintainers` for a project of their org, **Then** the appointment is stored with them as `decidedBy`, as it is when a platform admin appoints.
2. **Given** an org admin who also holds a maintainer appointment, **When** they try to renew their own, **Then** `403`.
3. **Given** a maintainer who is not an org admin, **When** they try to appoint, **Then** `403`.
4. **Given** the `maxAppointment` cap, **Then** an org admin cannot appoint beyond it, as for platform admins.

---

### User Story 4 — Platform admins see who the org admins are (Priority: P2)

A platform admin sees the owners of each linked org, whether each one is linked to a Lanyard user, and when the owners were last read.

**Why this priority**: DESIGN.md section 16, `org-admins` screen. Platform admins have to know who can decide in an org before they set up a project there.

**Acceptance Scenarios**:

1. **Given** a platform admin, **When** they open an org, **Then** they see its owners with GitHub login, picture, Lanyard name and TUM ID (where linked), and the time of the last read.
2. **Given** a platform admin, **When** they press "Read owners now", **Then** the owners are read again.

---

### Edge Cases

- **GitHub cannot be read**: the stored owners stay as they are, the read is retried at the next run, and platform admins are warned after 24 hours without a successful read. A stale list never grants rights to someone GitHub removed for more than 24 hours: after that, owner rights from that org are suspended until a read succeeds (OD-702).
- **Installation deleted or suspended**: the org is unusable (spec 004). Its stored owners keep no rights while the org is not `READY`.
- **Owner without a Lanyard account**: listed, no rights. Lanyard does not create placeholder users for owners.
- **Platform admin who is also an owner**: gets both sets of rights. Being platform admin alone still decides nothing (ORG-7).
- **Last owner removed**: GitHub does not allow an org without owners, so this does not happen.
- **Org renamed**: owners are stored by numeric GitHub ID, so nothing changes.

---

## Requirements *(mandatory)*

### Functional Requirements

**Reading the owners**

- **FR-001**: Organization Management MUST read the owners of each org with a verified installation through `ProvisioningCommands` (`GET /orgs/{org}/members?role=admin`, all pages) when the installation is verified, every night, after `organization` webhooks (debounced, a few minutes) and on request by a platform admin.
- **FR-002**: It MUST store, per org, the GitHub user ID and login of each owner and the time of the last successful read, and replace the stored set completely with each successful read.
- **FR-003**: Each change to the set MUST write an audit event (`ORG_ADMIN_ADDED`, `ORG_ADMIN_REMOVED`) with the GitHub login and, where linked, the Lanyard user, with actor `SYSTEM`.
- **FR-004**: `OrganizationCatalog` MUST answer "is this GitHub user ID an owner of org X" and "which orgs does this GitHub user own" from the stored set, for orgs in the state `READY` whose last successful read is at most 24 hours old (OD-702).

**Rights**

- **FR-005**: `PermissionService` MUST treat an org admin of a project's org as a maintainer of that project for every check that a maintainer passes: seeing project details and requests, deciding requests, switching requests on and off.
- **FR-006**: `PermissionService` MUST let org admins of the project's org appoint, renew and remove maintainers (`POST`, `PUT`, `DELETE /api/projects/{id}/maintainers…`) under the same rules as platform admins: end date at most `maxAppointment` ahead, and never on their own appointment.
- **FR-007**: The org admin is resolved from the caller's linked GitHub account on every request; nothing about org admins is stored on the user or in the token.
- **FR-008**: "Open for requests" (REQ-1) MUST count a linked org admin of the org as a decider, like an active maintainer.
- **FR-009**: A request by an org admin for a project of their own org MUST be refused with `409 already_has_access` (OD-701).
- **FR-010**: Lanyard MUST NOT add org admins to any project team and MUST NOT invite, remove or change an owner (GA-10, GA-12). The existing owner check in `REMOVE_FROM_ORG` stays.

**API and client**

- **FR-011**: `GET /api/me` MUST list the orgs where the caller is org admin (`orgAdminOf`: id and login).
- **FR-012**: `GET /api/organizations/{id}/admins` (org admins of that org and platform admins) MUST return the stored owners with GitHub ID, login, the matched Lanyard user (name, TUM ID) if any, and `readAt`.
- **FR-013**: `POST /api/organizations/{id}/admins/refresh` (platform admins) MUST start a read and return the new set.
- **FR-014**: `GET /api/projects/{id}/maintainers` MUST also return the org admins of the project's org, marked as such, and the public project list MUST NOT show org admins as maintainers.
- **FR-015**: The web client MUST show "Your organizations" in the navigation for org admins, with the projects of each org and their maintainers, and the maintainer actions on each project. The platform admin's org page MUST show the owners (`org-admins` mockup).

### Key Entities

- **GitHubOrgOwner** (new, Organization Management): org, GitHub user ID, login. One row per owner of each org.
- **GitHubOrg** gets `owners_read_at`, the time of the last successful read.

---

## Success Criteria *(mandatory)*

- **SC-001**: After a person is made owner on GitHub and links their account, they can decide requests in every project of that org within 5 minutes (webhook) or by the next nightly read.
- **SC-002**: After a person loses ownership, they can no longer decide or appoint within the same time.
- **SC-003**: In tests, no code path invites, removes or changes an owner on GitHub.
- **SC-004**: An org admin of one org gets `403` on every maintainer action in projects of another org.

---

## Constraints

- **Owners are never changed** (GA-12).
- **One source of truth** (DD-31): the owners come from GitHub; Lanyard stores only a copy for matching and listing.
- **Authorization in one place**: every check goes through `PermissionService` (AGENTS.md).

---

## Open Decisions

- **OD-701 — Requests by org admins in their own org.** *Decided 2026-12-07: the default.* An owner already has full access to every repo of the org. Default: refuse with `409 already_has_access`. Alternative: allow, so that the person has a developer membership if they later stop being an owner.
- **OD-702 — How stale an owner list may be.** *Decided 2026-12-07: the default.* Default: rights from an org whose owners were last read more than 24 hours ago are suspended until a read succeeds, and platform admins are warned. Alternative: keep the last list indefinitely.
- **OD-703 — Who may refresh the owners.** *Decided 2026-12-07: the default.* Default: platform admins and the org's own org admins.

---

## Assumptions

- Specs 001 to 006 are done.
- The App's Members permission lets an installation token list owners with `role=admin` (GITHUB_APP.md section 8). Confirm on the staging App together with item 9 of section 13.
