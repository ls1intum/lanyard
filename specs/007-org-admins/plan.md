# Implementation Plan: Org Admins from GitHub Owners

**Branch**: `007-org-admins` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

---

## Summary

A new owner read in Organization Management, a new table for the owners, and an org admin branch in `PermissionService`. The maintainer endpoints accept org admins. The web client gets "Your organizations" and the owner list on the platform admin's org page.

---

## Technical Context

**Language/Version**: Java 25, React 19

**Storage**: new table `github_org_owner`; new column `github_org.owners_read_at`

**Testing**: unit tests for `PermissionService` with every role combination; integration tests with the GitHub stub for the read, the webhook debounce and the 24-hour cutoff; client tests for the navigation

**Constraints**: Access Management may not read Organization Management's tables; it asks `OrganizationCatalog`

---

## Constitution Check

- Controllers delegate to `PermissionCheck` (AGENTS.md) ✅
- Access Management calls `OrganizationCatalog`, never the other way round (DESIGN.md section 5) ✅
- GitHub reads go through `ProvisioningCommands`; no GitHub client outside Provisioning ✅
- No GitHub write is added ✅

---

## Source Code

```text
server/src/main/java/de/tum/cit/aet/lanyard/
├── provisioning/
│   ├── ProvisioningCommands.java               MODIFY  listOwners(installationId, orgLogin)
│   └── internal/github/GitHubTeams.java        MODIFY  GET /orgs/{org}/members?role=admin, paginated
├── organization/
│   ├── OrganizationCatalog.java                MODIFY  isOwner(orgId, githubUserId), ownedOrgs(githubUserId), owners(orgId)
│   ├── OrganizationEvents.java                 MODIFY  OrgAdminsChanged(orgId)
│   └── internal/
│       ├── GitHubOrgOwner.java                 NEW
│       ├── GitHubOrgOwnerRepository.java       NEW
│       ├── OwnerReads.java                     NEW     read, diff, store, audit; nightly job and debounce
│       └── InstallationChecks.java             MODIFY  read owners after a successful verification
├── provisioning/internal/WebhookInbox.java     MODIFY  organization member_added/removed → owner read
├── access/internal/PermissionService.java      MODIFY  org admin branch; appoint rules
├── access/internal/AccessService.java          MODIFY  409 already_has_access; open-for-requests counts org admins
├── identity/UserDirectory.java                 MODIFY  githubUserId(userId), usersByGithubIds(ids)
└── webapi/internal/
    ├── MeController.java                       MODIFY  orgAdminOf
    ├── OrganizationController.java             MODIFY  GET admins, POST admins/refresh
    └── MaintainerController.java               MODIFY  org admins in the maintainer list

server/src/main/resources/db/changelog/changes/012_organization_owners.xml   NEW

client/src/features/
├── organizations/OrgAdminPages.tsx             NEW     "Your organizations": projects and maintainers
├── organizations/OrganizationOwners.tsx        NEW     owner list on the platform admin's org page
└── layout/Navigation.tsx                       MODIFY  entry for org admins
```

---

## Decisions

- **Where the role check happens.** `PermissionService.maintains(caller, project)` becomes `activeMaintainer || orgAdmin(caller, orgOf(project))`. `orgAdmin` asks `UserDirectory` for the caller's GitHub ID and `OrganizationCatalog.isOwner`. One extra query per check; no cache in the first version.
- **Appointment rule.** `canAppointMaintainer(caller, project) = platformAdmin || orgAdmin(caller, orgOf(project))`. Renewing or removing your own appointment is refused before this check.
- **Debounce.** A webhook stores `owners_stale_since` in memory per org; the job reads 3 minutes after the last event. The nightly read covers a lost event.
- **24-hour cutoff.** `isOwner` returns false when `owners_read_at` is older than 24 hours (OD-702). The admin alert of spec 006 warns the platform admins once a day.

---

## API

| Method | Path | Who | Change |
|---|---|---|---|
| GET | `/api/me` | any | adds `orgAdminOf: [{id, login}]` |
| GET | `/api/organizations/{id}/admins` | O, P | new |
| POST | `/api/organizations/{id}/admins/refresh` | O, P | new |
| GET | `/api/projects/{id}/maintainers` | M, O, P | adds `orgAdmins` |
| POST, PUT, DELETE | `/api/projects/{id}/maintainers…` | O, P | was P |
| GET | `/api/projects/{id}/requests`, POST `approve`, `reject`, PUT `accepts-requests` | M, O | was M |
| POST | `/api/projects/{id}/requests` | S | `409 already_has_access` for an org admin of the org |

Run `./gradlew updateApi` and regenerate the web client.
