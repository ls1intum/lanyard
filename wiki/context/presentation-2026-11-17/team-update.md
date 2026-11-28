# Lanyard – Team Update

17.11.2026

---

## 1. Goal and MVP scope (until end of November)

- **Modular architecture**, so we can add more account types later (Slack, Keycloak groups, …).
- MVP focus:
  - **Keycloak ↔ GitHub user mapping**: first step is mapping the TUM account to the GitHub account.
  - **Onboarding users to GitHub through the app** (invitation into the org and project team + expiry workflow).

## 2. Principles

- **No custom permissions, long term.** Nobody adds users manually on GitHub. Every access is granted in Lanyard and tracked there (audit log).
- **Architecture as simple as possible.**
- **As few roles as possible**

## 3. Roles

Four roles, from top to bottom (terms as in `REQUIREMENTS.md`, section 3; updated on 2026-11-26 to the simplified data model):

| Role | Comes from | Can do |
| --- | --- | --- |
| **Platform admin** | The only Keycloak role (`lanyard-admin`) | Links GitHub organizations, creates projects, maps repos, appoints maintainers, sees everything. Does not approve requests unless also a maintainer |
| **Organization admin** | An owner of the GitHub organization, read from GitHub | Maintainer of every project in the org. Appoints maintainers |
| **Project maintainer** | Appointed in Lanyard by a platform admin or an org admin | Reviews, approves or rejects requests for the project, sees its members |
| **User (developer)** | Any TUM account | Links GitHub, accepts the code of conduct, requests developer access, sees own memberships |


## 4. User expiry

- Every user has an expiry date, **at most 12 months**.
- For now we build **12 months for everyone** (no other durations yet).
- **One month before expiry** the user gets an email that their access to our organizations will end.
- On the expiry date Lanyard removes the user from the team and, if they are in no other project, from the organization.

## 5. Tech stack

- **Client:** React (with `@tumaet/ui-react`).
- **Server:** Spring Boot.
- **Client code is generated from the server code** (API client generated from the server's API definition).

## 6. UI

- **Overview of all organizations** in the Lanyard UI.
- We migrate to **one GitHub organization per doctoral candidate**.
- **Roles and permissions** of each user are shown in the UI.

## 7. Demo

- [ ] **TODO: show the UI** – open `mockups/overview.html` in the browser (index of all screens by role).


---

## Questions to the team

1. **Are we happy with these user roles and their permissions?**
2. **Where do we store the mappings (TUM account ↔ GitHub account)?**
   - **Option A:** in Lanyard itself (own database).
   - **Option B:** in Keycloak, as custom user attributes.
