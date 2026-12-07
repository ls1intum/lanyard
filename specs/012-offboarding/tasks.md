# Tasks: Offboarding

- [x] T001 Migration: `user_account.offboarded_at`; `EndReason.OFFBOARDED`; `GrantStatus.CANCELLED`
- [x] T002 `UserDirectory.markOffboarded`, offboarding date on accounts
- [x] T003 `AccessWorkflow.offboard` with preview; integration test in a `MANUAL` org (SC-001); the GitHub stub serves one org, so the second org is a second project
- [x] T004 `GET /api/users`, `POST /api/users/{id}/offboard`; `403` and `409 own_offboarding`
- [x] T005 `requester.offboardedAt` on the review
- [x] T006 Web client: People page with search and offboarding dialog; workflow test and axe check
- [x] T007 Platform admin guide
- [ ] T008 Run [quickstart.md](quickstart.md) on the staging App
