# Implementation Plan: Audit Log and Request History

**Spec**: [spec.md](spec.md) · No migration; index `audit_event (occurred_at)` and `(project_id, occurred_at)` in `018`.

- **Platform**: `AuditLog.search(AuditQuery)` returns a page; `AuditQuery` carries the scope (all, or org and project IDs) and the filters.
- **Access Management**: `PermissionCheck.auditScope(caller)` from maintainer memberships, owned orgs and the platform admin role; `ReviewItem.otherMemberships`.
- **API**: `GET /api/audit-events` with `format`.
- **Web client**: **Manage → Audit log** for maintainers, org admins and platform admins, with filters in the address, and the other memberships on the review card.
