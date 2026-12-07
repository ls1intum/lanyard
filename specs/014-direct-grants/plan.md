# Implementation Plan: Direct Grants and Direct Extensions

**Spec**: [spec.md](spec.md) · Migration `018_access_phase_two.xml`

- `access_grant.reason` (text); a waiting direct grant is `origin = ASSIGNED`, `kind = NEW`, `status = APPROVED`, `membership_id IS NULL`, `role` developer; the partial index `one_waiting_grant` (project, user) keeps one per person and project.
- `AccessWorkflow`: `grantCandidates`, `grantDirectly`, `waitingGrants(caller)`, `acceptGrant`, `cancelGrant`, `directGrants(project)`, `extendDirectly`; `DirectGrantJob` (hourly) lapses grants.
- `/api/me` open step `ACCEPT_GRANT`; `GET /api/me/grants`.
- Web client: "Grant access" dialog with candidate search on the project's Members tab, waiting grants list with "Cancel", "Extend" on active rows, acceptance page `/grants/{id}` with the code of conduct, setup banner for the open step.
