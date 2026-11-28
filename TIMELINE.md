# Lanyard: MVP timeline

Status: draft, 2026-11-09, adjusted on 2026-11-26 to the simplified data model (no choice of period in the MVP). Plans the first iteration of [MVP.md](MVP.md) (core steps C0 to C4 of [PROJECT_LAYOUT.md](PROJECT_LAYOUT.md), section 6) up to the switch-over around the holidays (24.12.2026 to 06.01.2027).

## Assumptions

- **Capacity: 6 hours per week for Lanyard** (12 hours of work minus about 6 hours of other obligations). No work on Lanyard from 24.12. to 06.01.
- Built with coding agents, along the AGENTS.md files and skills of PROJECT_LAYOUT section 7.
- Starting point on 09.11.: requirements, design, GitHub App specification, diagrams and mockups are done; no code exists.
- Until 23.12. that gives **about 38 to 39 hours**.

## Estimate

| Step | What | Hours |
| --- | --- | --- |
| Prep | Questions to ITG, the code of conduct URL, VM, Keycloak client, AET platform org, staging App and sandbox org | 2 |
| C0 Skeleton | Repo, both builds, Compose, Flyway, CI with GHCR, first version of the React API client generator | 9 |
| C1 Sign-in | Keycloak login, `lanyard-admin`, GitHub link, picture confirmation, maintainers with end dates | 7 |
| C2 Setup | Worker, GitHub team connector, link GitHub org with installation check, public list, projects with teams; GITHUB_APP.md section 13 on the staging App | 9 |
| C3 Request | Code of conduct, request (12 months from joining the team), review queue, approve or reject with a comment, invitation | 8 |
| Go-live | Production GitHub App, deployment on the VM, end-to-end test on staging | 4 |
| C4 Time limit | Expiry job, removal from team and org, daily retry | 4 |
| **Total** | without buffer | **43** |

With a usual buffer of 20 to 30 %, the full MVP is about 52 to 56 hours, or 9 working weeks at 6 hours. That lands in the second half of January, not before the holidays.

## Plan: go live on 22.12. without C4, add C4 in January

The switch can still happen before the holidays, because C4 is not needed on day one: in the MVP every developer membership lasts 12 months from the day the person joins the developers team, so nothing approved on 22.12. ends before December 2027. Only a maintainer appointment could end earlier; until C4 is live, its end date must be at least one month away (a small limit that is lifted with C4).

| Week | Dates | Hours | Goal | Done when |
| --- | --- | --- | --- | --- |
| 1 | 09.11. to 15.11. | 6 | Prep, C0 start | Questions to ITG sent; repo with both builds and Compose runs locally |
| 2 | 16.11. to 22.11. | 6 | C0 done, C1 start | CI publishes images; generated client is in use; Keycloak login works |
| 3 | 23.11. to 29.11. | 6 | C1 done | GitHub link and picture confirmation work; maintainers with end dates. **Needs the ITG answer on the token claims** |
| 4 | 30.11. to 06.12. | 6 | C2 | Worker and GitHub connector; add org with installation check against the staging App |
| 5 | 07.12. to 13.12. | 6 | C2 done, C3 start | Projects with teams and repo roles; public list; code of conduct stored |
| 6 | 14.12. to 20.12. | 6 | C3 done, go-live prep | Request, review and invitation end to end on staging; production App registered; VM ready |
| 7 | 21.12. to 23.12. | 2 to 3 | **Go-live on Tue 22.12.** | First org and project set up in production; one test request approved |
| | 24.12. to 06.01. | 0 | Quiet period | Few users while it runs |
| 8 | 07.01. to 17.01. | about 9 | C4 and fixes | Expiry job and retry live; the end-date limit for maintainer appointments removed. **Must be live before 22.01.** |

Go-live is on 22.12. and not inside the holiday window: on 21.12. to 23.12. the ITG (Keycloak) and the GitHub org owners can still be reached if something breaks, and the following two weeks are quiet anyway.

Switching on the MVP does not touch existing access: nothing is imported and the check for access outside Lanyard (PRJ-6) is not in this iteration, so nobody is removed. The real risk point is later, when enforcement is switched from dry run to enforcing (slice 6). That is the step that should go into a quiet period.

## Checkpoints

- **27.11. (end of week 3):** C1 done, the ITG answer is there. If not, go-live moves after the holidays.
- **11.12. (end of week 5):** C2 done. If not, go-live moves after the holidays (week of 11.01.), with C4 included.
- **18.12.:** request flow complete on staging. Otherwise no go-live before the holidays.

## Dependencies on others

| What | From whom | Needed by |
| --- | --- | --- |
| `lanyard-admin` role and TUM ID, name and email in the token (question 2) | ITG | 23.11. |
| Keycloak client for Lanyard (test and production) | ITG | 23.11. |
| URL of the AET page with the code of conduct (COC-2) | AET | 07.12. |
| AET platform org with two owners, staging App, sandbox org | AET org owners | 30.11. |
| VM with Docker and a DNS name | ITG/AET | 14.12. |
| Production App installed in the first real org | Owner of that GitHub org | 21.12. |

## Risks and ways to save time

- **No buffer.** The plan uses every hour before the holidays (39 hours for prep, C0 to C3 and the go-live). Every week of delay on the ITG answer moves go-live by a week.
- **The own React API client generator (PL-1)** is a small project of its own. For the MVP, a first version that only covers the endpoints of C1 to C3 saves time.
- **Admin screens (C2):** platform admins are few, so plain forms are enough for now; the mockup polish can wait.
- **If there are 12 hours per week for Lanyard** (other obligations outside the 12 hours): the full MVP with C4 and buffer is done by about 11.12., and the go-live a week earlier (17.12.) works.
