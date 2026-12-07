# Implementation Plan: Org Cleanup Modes

**Spec**: [spec.md](spec.md) · Migration `016_organization_cleanup_mode.xml`

- **Organization Management**: `github_org.cleanup_mode` (`AUTOMATIC`, `MANUAL`, default `AUTOMATIC`); `OrganizationCatalog.cleanupMode(org)`, `setCleanupMode(org, mode, actor)` with audit `CLEANUP_MODE_CHANGED`.
- **Access Management**: `MembershipLifecycle.end` queues `REMOVE_FROM_ORG` only when the org is `AUTOMATIC` or the end is an offboarding; `AccessWorkflow.formerMembers(org)` returns the GitHub IDs of people with an ended membership in the org and none open.
- **Enforcement**: `Comparison` gets the cleanup mode and the former members; in `AUTOMATIC` an `ORG_MEMBER_WITHOUT_PROJECT` of a former member plans `REMOVE_FROM_ORG` (dedupe `enf:{org}:REMOVE_FROM_ORG:-:user-{id}`). `Enforcement.cleanupList(org)` and `removeFromOrg(org, githubIds, actor)`; `changeCleanupMode` with preview.
- **API**: `PUT /api/organizations/{id}/cleanup-mode` (O), `GET /api/organizations/{id}/cleanup-list` (O, P), `POST /api/organizations/{id}/cleanup-list/removals` (O).
- **Web client**: on the Access checks page a "Cleanup mode" card with the switch and preview, and the cleanup list with checkboxes and "Remove from organization".
