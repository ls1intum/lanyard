# Implementation Plan: Revoke, Withdraw and Justify

**Spec**: [spec.md](spec.md) · Migration `018_access_phase_two.xml`

- `access_grant.justification` (text, ≤ 1,000), `GrantStatus.WITHDRAWN`; the status check constraint gets `WITHDRAWN` and `CANCELLED`.
- `AccessWorkflow.revoke(membership, comment, caller)`, `withdraw(grant, caller)`; `request` and `requestExtension` take `justification`.
- `PermissionCheck.requireRevocation(caller, project)`: maintains or platform admin.
- API: `POST /api/memberships/{id}/revoke`, `POST /api/requests/{id}/withdraw`; `justification` on `NewRequest` and `ExtensionRequest`; `justification` on `ReviewItem` and `OwnRequest`.
- Web client: "Revoke" in the member table, justification field on the request and extension forms, "Withdraw request" on the request status page.
