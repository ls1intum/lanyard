# Implementation Plan: Offboarding

**Spec**: [spec.md](spec.md) · Migrations `017_identity_offboarding_notifications.xml`, `018_access_phase_two.xml`

- **Identity**: `user_account.offboarded_at`; `UserDirectory.markOffboarded(id)`, `search(q)` already exists, `Account.offboardedAt`.
- **Access Management**: `AccessWorkflow.offboard(user, preview, caller)`: locks the user, ends every open membership with `EndReason.OFFBOARDED` through `MembershipLifecycle.end(..., forceOrgExit = true)`, cancels open grants (`GrantStatus.CANCELLED`), audits `USER_OFFBOARDED`. `ReviewItem.requester.offboardedAt`.
- **API**: `GET /api/users?q=` and `POST /api/users/{id}/offboard?preview=` (P) in a new `UserController`.
- **Web client**: **Manage → People** for platform admins: search, details, "Offboard" with preview dialog.
