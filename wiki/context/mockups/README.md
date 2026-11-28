# Lanyard UI mockups

Clickable mockups of every Lanyard screen, with sample data. They are **built with the real React component library** [`@tumaet/ui-react`](https://github.com/ls1intum/tum-aet-ui-react) (the React version of TUM AET UI), so what you see is what the client will look like, and the pages can become the first screens of the client. They follow the [AET UI/UX guidelines](https://github.com/ls1intum/ui-ux-guidelines). Requirement IDs refer to [REQUIREMENTS.md](../REQUIREMENTS.md) (state 2026-11-27, after the proposed compromise with the IT group, which has not confirmed it yet).

## Open the mockups

- Open `overview.html` in a browser. It lists every screen by role. The files work straight from disk.
- The moon icon in the header switches between light and dark mode; `?theme=dark` in the address does the same. `add-org.html` and the other wizards accept `?step=2`.
- Dialogs, menus, selects, tabs, the date picker and the wizards work; nothing is saved.
- Resize the window to see the phone layout: below 52 rem the sidebar becomes a drawer behind the burger button.
- Everything is sample data. The date in the mockups is fixed to **21 October 2026** so the screenshots are repeatable.

## Build

```sh
pnpm install          # installs @tumaet/ui-react from npm
node build.mjs        # writes <page>.html and assets/
pnpm exec tsc         # type check
```

If `node build.mjs` stops with an esbuild error about the wrong platform, the binary in `node_modules` is gone: this folder sits in the iCloud-synced Documents folder, which can drop native binaries. Run `pnpm install` again, or build from a copy outside iCloud.

Pages are React components in `src/pages/`, server-rendered to static HTML and hydrated by `assets/app.js` (a classic script, so it works from `file://`). How to add or change a page, the sample data and the checks to run are in [AGENTS.md](AGENTS.md). The first version of the mockups (static HTML from a Python script) is kept in `../mockups-v0-static/`; delete it when you no longer need it.

## Screens

The screens follow the roles of the data model of 2026-11-26 (DESIGN.md section 7), updated on 2026-11-27. Developers request access. Maintainers decide on requests and see the maintainers of their project read only. Organization admins are the owners of the GitHub organization, read from GitHub, with no end date; they are maintainers of every project and appoint its maintainers. Platform admins link organizations, create and set up projects and appoint maintainers. The AET guidelines are one set for all projects, and a rejection needs a comment. The period presets in the request are the version after the MVP; the MVP has no choice (DESIGN.md DD-6).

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

`screenshots/` has a PNG of every screen in light mode (`<page>.png`), dark mode (`<page>-dark.png`) and on a phone (`<page>-phone.png`).

## Checked

Every page was loaded in Chromium in light and dark mode at 1200 and 390 px width: no console errors, no horizontal scrolling, one `h1`, no dead links, and no axe-core violations (including colour contrast). Keyboard operation beyond what the library provides, screen readers and real phones were not tested. After the role update of 2026-11-27 every page was loaded again in headless Chrome in light and dark mode at 1200 and 390 px width, with no console errors or hydration warnings and no horizontal scrolling, and the screenshots were taken again; axe-core was not run again.
