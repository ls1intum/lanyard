---
title: People, audit log and mail
sidebar_position: 6
---

# People, audit log and mail

## Offboard a person

When someone leaves TUM or a group, open **Manage → People**, search by TUM ID, name or GitHub login, and select **Offboard**. Lanyard first shows the memberships it will end and the open requests and grants it will cancel. Confirm with **Offboard**. Lanyard then:

- ends every pending and active membership, including maintainer appointments;
- cancels open requests, extension requests and direct grants;
- removes the person from every team and from every GitHub organization it manages, also where org admins clean up by hand.

You cannot offboard yourself. If the person signs in again later, they can request access as usual; maintainers see the offboarding date on the review.

## Unlink a wrongly linked GitHub account

A person's GitHub link is permanent for them, but a platform admin can remove it when the wrong account was linked. Open **Manage → People**, find the person and select **Unlink GitHub**.

Lanyard only unlinks a person without pending or active memberships, open requests or direct grants waiting for acceptance; otherwise it tells you to offboard them first. Offboarding removes the wrongly linked account from every team and organization. Unlinking itself changes nothing on GitHub.

After unlinking, the person links a GitHub account and confirms its picture again at their next sign-in, and can then request access as usual. The GitHub account that was unlinked is free to be linked by its owner. The audit log records the unlinked account as **GITHUB_UNLINKED**. You cannot unlink yourself.

## Audit log

**Manage → Audit log** lists every change Lanyard records: requests and decisions, revocations, grants and extensions, appointments, offboardings, settings and GitHub changes. Platform admins see all events, org admins the events of their organizations, and maintainers those of their projects. Search the action, subject and details, filter by action and date, and choose the order. **Export CSV** and **Export JSON** download up to 10,000 events with the same filters. Cells that a spreadsheet would read as a formula are prefixed with an apostrophe.

When Lanyard deletes an inactive account, it also deletes the events about that person. Events in which they acted for others remain, and the audit log shows the actor as **Someone**.

## Mail

Lanyard sends all mails through `LANYARD_MAIL_*`. It stores each mail first and sends it within a minute; if the relay refuses it, Lanyard tries again with growing pauses for 24 hours and then drops it.

| Mail | Recipients | When |
| --- | --- | --- |
| New request | Active maintainers of the project, or its org admins while it has none | A request or extension request arrives; a direct grant lapsed (to its grantor) |
| Decision | The person | A request is approved or rejected; access is granted, extended or revoked |
| Access ends | The person | 14 and 3 days before a developer membership ends, at 07:00 Europe/Berlin |
| Appointment ends | The maintainer, the org admins and the platform admins | 14 and 3 days before a maintainer appointment ends |
| Invitation waiting | The person | Once, 3 days after a GitHub invitation that is still open |
| No maintainer | Org admins and platform admins | The last active maintainer of a project leaves |
| Weekly digest | Maintainers; org admins for projects without one | Mondays at 08:00 Europe/Berlin, listing the memberships that end within 14 days |
| Errors | Platform admins and the project's maintainers | A GitHub change failed, see [How Lanyard changes GitHub](./github-changes.md) |

Everyone chooses the mails they get under their name → **Email settings**. Error mails cannot be switched off. Set the reminder offsets with `LANYARD_ACCESS_REMINDEROFFSETS`, for example `P14D,P3D`; the digest covers the largest offset.
