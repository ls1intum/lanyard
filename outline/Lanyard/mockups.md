# Lanyard UI mockups

Clickable mockups of every Lanyard screen, with sample data, made before the web client existed. They were built with the React component library [`@tumaet/ui-react`](https://github.com/ls1intum/tum-aet-ui-react) and follow the [AET UI/UX guidelines](https://github.com/ls1intum/ui-ux-guidelines). The web client took over their shell, tokens, icons and pages, so the mockup source code was removed from the repository; this page keeps the screen list and the screenshots as the visual record. Requirement IDs refer to the [requirements](requirements.md) (state 2026-11-27, after the proposed compromise with the IT group). Everything is sample data, and the date is fixed to **21 October 2026**.

The mockup source is in the repository history: [wiki/context/mockups at eefc9ef](https://github.com/ls1intum/lanyard/tree/eefc9ef/wiki/context/mockups).

## Screens

The screens follow the roles of the data model of 2026-11-26 ([design](design.md) section 7), updated on 2026-11-27. Developers request access. Maintainers decide on requests and see the maintainers of their project read only. Organization admins are the owners of the GitHub organization, read from GitHub, with no end date; they are maintainers of every project and appoint its maintainers. Platform admins link organizations, create and set up projects and appoint maintainers. The AET guidelines are one set for all projects, and a rejection needs a comment. The period presets in the request are the version after the MVP; the MVP has no choice (DESIGN.md DD-6).

| Role | Screen | File | What it shows |
| --- | --- | --- | --- |
| Everyone | Landing page | `index.html` | Value in one sentence, sign-in, five steps, project preview, FAQ. No login wall (ACC-1, ORG-1, PRJ-1) |
| Everyone | Projects | `projects.html` | Orgs and projects as cards, search and org filter, maintainers' names (ORG-1, PRJ-1) |
| Everyone | About | `about.html` | Features, contributors, version and commit, imprint and privacy |
| Everyone | Overview | `overview.html` | Index of all screens by role with requirement IDs |
| Developer | First sign-in | `home-new.html` | Setup checklist and empty state (ACC-1, ACC-2, ACC-4) |
| Developer | Account setup | `setup.html` | Link GitHub (permanent), confirm the GitHub picture (ACC-2 to ACC-4, ACC-5, COC-1) |
| Developer | Settings | `settings.html` | Linked accounts, email settings (a maintainer also gets new requests, a weekly list of students whose access ends soon and appointment reminders), idle-account notice, delete my data (REQ-10, REQ-6, MEM-4, ACC-5, ACC-8, DD-28, ACC-3) |
| Developer | Your access | `home.html` | One pass per project, extension dialog, withdraw, an extension left open after expiry, requests (REQ-5, REQ-8, MEM-1 to MEM-4) |
| Developer | Projects, signed in | `projects-signed-in.html` | The same cards with your status on each (REQ-1, REQ-5) |
| Developer | Request access | `request.html` | Presets 1/4/6/9/12 months counted from the day you join the team, or a date up to 12 months out, justification, AET code of conduct and AET guidelines, review (REQ-1, REQ-2, REQ-7, COC-1 to COC-4, ORG-5) |
| Developer | Request status | `request-status.html`, `request-rejected.html` | Timeline and withdraw; the maintainer's rejection comment and resubmit (REQ-3, REQ-8, MEM-3, REQ-5) |
| Maintainer | Requests | `review.html` | Queue and detail, GitHub and Slack picture with confirmation, end date at most 12 months from the request day, reject with a required comment, extension left open after expiry, flag for a person offboarded earlier (REQ-3, REQ-2, REQ-7, MEM-3, ACC-4, ACC-7, OVW-4, REQ-4, REQ-9) |
| Maintainer | Members | `members.html` | Members with extend, revoke and direct grant (waiting for acceptance until the person accepts the code of conduct at the next sign-in); maintainers with appointment end dates, read only for maintainers. A mockup switch (or `?as=orgadmin&tab=maintainers`) shows the organization admin's view, who appoints, renews and removes them (OVW-1 to OVW-3, REQ-9, COC-1, PRJ-5, MEM-1) |
| Maintainer | Project settings | `project-settings.html` | Requests switch, resources with fixed GitHub roles, who sees what; archive (cancels open requests and extension requests) and delete for platform admins (REQ-1, PRJ-4, PRJ-9, PRJ-10, PRJ-2, PRJ-3, PRJ-5) |
| Org admin | Projects | `org.html` | Projects, maintainers with end dates and the way to appoint, renew and remove them, the org admins as read from the GitHub owners (ORG-4, PRJ-1, PRJ-5, ORG-1, PRJ-9) |
| Org admin | Access checks | `enforcement.html` | Dry run, last run, findings, per-resource switch (ignores only that team and its members), legacy exemptions, manual cleanup (PRJ-6, PRJ-8, LEG-1, ORG-8) |
| Org admin | Audit log | `audit.html` | Filters, old and new values, export (MEM-5, OVW-5) |
| Org admin | Organization settings | `org-settings.html` | Cleanup mode, GitHub App status, period presets and guidelines read-only (set by the platform configuration) (ORG-3, ORG-5, ORG-8, REQ-2, ORG-4) |
| Platform admin | Organizations | `platform-orgs.html` | Status of each organization, GitHub App state (ORG-1 to ORG-3) |
| Platform admin | Add organization | `add-org.html` | Install tutorial for the GitHub org owner, verification, the owners read from GitHub (ORG-2 to ORG-4, ORG-6) |
| Platform admin | New project | `project-new.html` | Repo mapping with warnings and counts, team takeover review, first maintainer, resources (PRJ-2, PRJ-3, PRJ-5, PRJ-10, PRJ-1) |
| Platform admin | Organization admins | `org-admins.html` | The owners of each organization, read from GitHub and matched to Lanyard users; read only (ORG-4) |
| Platform admin | Platform admins | `platform-admins.html` | The one Keycloak role and what it can and cannot do (ORG-7) |
| Platform admin | Users | `users.html` | Offboard and delete a user, idle accounts (ACC-7, ACC-8, DD-28, ACC-3, OVW-1) |
| Platform admin | Audit log | `audit-platform.html` | The audit log across organizations |

The screenshots below show every screen in light mode, dark mode and on a phone.

## Checked

Every page was loaded in Chromium in light and dark mode at 1200 and 390 px width: no console errors, no horizontal scrolling, one `h1`, no dead links, and no axe-core violations (including colour contrast). Keyboard operation beyond what the library provides, screen readers and real phones were not tested. After the role update of 2026-11-27 every page was loaded again in headless Chrome in light and dark mode at 1200 and 390 px width, with no console errors or hydration warnings and no horizontal scrolling, and the screenshots were taken again; axe-core was not run again.

## Screenshots

### index

![index, light](mockups/screenshots/index.png)

![index, dark](mockups/screenshots/index-dark.png)

![index, phone](mockups/screenshots/index-phone.png)

### projects

![projects, light](mockups/screenshots/projects.png)

![projects, dark](mockups/screenshots/projects-dark.png)

![projects, phone](mockups/screenshots/projects-phone.png)

### about

![about, light](mockups/screenshots/about.png)

![about, dark](mockups/screenshots/about-dark.png)

![about, phone](mockups/screenshots/about-phone.png)

### overview

![overview, light](mockups/screenshots/overview.png)

![overview, dark](mockups/screenshots/overview-dark.png)

![overview, phone](mockups/screenshots/overview-phone.png)

### home-new

![home-new, light](mockups/screenshots/home-new.png)

![home-new, dark](mockups/screenshots/home-new-dark.png)

![home-new, phone](mockups/screenshots/home-new-phone.png)

### setup

![setup, light](mockups/screenshots/setup.png)

![setup, dark](mockups/screenshots/setup-dark.png)

![setup, phone](mockups/screenshots/setup-phone.png)

### settings

![settings, light](mockups/screenshots/settings.png)

![settings, dark](mockups/screenshots/settings-dark.png)

![settings, phone](mockups/screenshots/settings-phone.png)

### home

![home, light](mockups/screenshots/home.png)

![home, dark](mockups/screenshots/home-dark.png)

![home, phone](mockups/screenshots/home-phone.png)

### projects-signed-in

![projects-signed-in, light](mockups/screenshots/projects-signed-in.png)

![projects-signed-in, dark](mockups/screenshots/projects-signed-in-dark.png)

![projects-signed-in, phone](mockups/screenshots/projects-signed-in-phone.png)

### request

![request, light](mockups/screenshots/request.png)

![request, dark](mockups/screenshots/request-dark.png)

![request, phone](mockups/screenshots/request-phone.png)

### request-status

![request-status, light](mockups/screenshots/request-status.png)

![request-status, dark](mockups/screenshots/request-status-dark.png)

![request-status, phone](mockups/screenshots/request-status-phone.png)

### request-rejected

![request-rejected, light](mockups/screenshots/request-rejected.png)

![request-rejected, dark](mockups/screenshots/request-rejected-dark.png)

![request-rejected, phone](mockups/screenshots/request-rejected-phone.png)

### review

![review, light](mockups/screenshots/review.png)

![review, dark](mockups/screenshots/review-dark.png)

![review, phone](mockups/screenshots/review-phone.png)

### members

![members, light](mockups/screenshots/members.png)

![members, dark](mockups/screenshots/members-dark.png)

![members, phone](mockups/screenshots/members-phone.png)

### project-settings

![project-settings, light](mockups/screenshots/project-settings.png)

![project-settings, dark](mockups/screenshots/project-settings-dark.png)

![project-settings, phone](mockups/screenshots/project-settings-phone.png)

### org

![org, light](mockups/screenshots/org.png)

![org, dark](mockups/screenshots/org-dark.png)

![org, phone](mockups/screenshots/org-phone.png)

### enforcement

![enforcement, light](mockups/screenshots/enforcement.png)

![enforcement, dark](mockups/screenshots/enforcement-dark.png)

![enforcement, phone](mockups/screenshots/enforcement-phone.png)

### audit

![audit, light](mockups/screenshots/audit.png)

![audit, dark](mockups/screenshots/audit-dark.png)

![audit, phone](mockups/screenshots/audit-phone.png)

### org-settings

![org-settings, light](mockups/screenshots/org-settings.png)

![org-settings, dark](mockups/screenshots/org-settings-dark.png)

![org-settings, phone](mockups/screenshots/org-settings-phone.png)

### platform-orgs

![platform-orgs, light](mockups/screenshots/platform-orgs.png)

![platform-orgs, dark](mockups/screenshots/platform-orgs-dark.png)

![platform-orgs, phone](mockups/screenshots/platform-orgs-phone.png)

### add-org

![add-org, light](mockups/screenshots/add-org.png)

![add-org, dark](mockups/screenshots/add-org-dark.png)

![add-org, phone](mockups/screenshots/add-org-phone.png)

### project-new

![project-new, light](mockups/screenshots/project-new.png)

![project-new, dark](mockups/screenshots/project-new-dark.png)

![project-new, phone](mockups/screenshots/project-new-phone.png)

### org-admins

![org-admins, light](mockups/screenshots/org-admins.png)

![org-admins, dark](mockups/screenshots/org-admins-dark.png)

![org-admins, phone](mockups/screenshots/org-admins-phone.png)

### platform-admins

![platform-admins, light](mockups/screenshots/platform-admins.png)

![platform-admins, dark](mockups/screenshots/platform-admins-dark.png)

![platform-admins, phone](mockups/screenshots/platform-admins-phone.png)

### users

![users, light](mockups/screenshots/users.png)

![users, dark](mockups/screenshots/users-dark.png)

![users, phone](mockups/screenshots/users-phone.png)

### audit-platform

![audit-platform, light](mockups/screenshots/audit-platform.png)

![audit-platform, dark](mockups/screenshots/audit-platform-dark.png)

![audit-platform, phone](mockups/screenshots/audit-platform-phone.png)
