---
title: Review access requests
sidebar_position: 1
slug: /
---

# Review access requests

A platform admin or an org admin appoints maintainers by TUM ID and sets an end date. The owners of the GitHub organization are its org admins: once they link their GitHub account, they review requests in every project of the organization without an appointment, see [Org admins](/admin/org-admins). Sign in with TUM, [link GitHub and confirm your picture](/user/), then accept any GitHub invitation. Once GitHub adds you to the maintainers team, you can review requests for that project.

## Approve or reject

1. Open **Manage** and select the project's **requests**. The menu shows the number of requests waiting for review.
2. Check the requester's name, TUM ID, GitHub login, and profile picture. The review also shows when the person accepted the code of conduct, their justification if they wrote one, and their other memberships, current and ended. If a platform admin offboarded the person before, the review says so with the date.
3. Check the requested period. To give shorter access, enter another end date under **Approve with another end date**; it must lie within 12 months of the request.
4. Confirm that the picture shows the requester, then select **Approve**. Lanyard queues the GitHub invitation or adds the requester directly if they already belong to the organization.
5. To reject a request, select **Reject** and write a comment with the reason and any next step. The requester sees the comment.

Another active maintainer must decide any request you submitted yourself. If **Approve** fails because project setup is incomplete, ask a platform admin to check the App installation and team setup.

## Extensions

Requests marked **Extension** come from people who already have access and ask for more time. The review shows their current and requested end dates. Approving an active membership's extension moves its end date and changes nothing on GitHub. If the membership ended while the extension was open, approving it creates a new membership with a new GitHub invitation; choose a new end date if the requested one has passed.

## Members

The project's **Members** tab lists everyone with developer or maintainer access, with their GitHub login, state, start and end dates, and open extensions. Search by TUM ID, GitHub login or name, and filter by role, state or end date. The filters stay in the page address, so you can share a filtered list.

On a developer's row:

- **Revoke** ends the access now and removes it from GitHub. Add an optional comment; the person gets a mail with it, which does not name you.
- **Extend** moves the end of an active membership to a new last day, within 12 months from today. Enter a reason; it goes to the audit log. Nothing changes on GitHub.

Maintainer appointments are managed on the **Maintainers** page.

## Grant access without a request

Select **Grant access** on the **Members** tab to give access to someone who held a membership in any project before and has a linked GitHub account. Type a TUM ID, name or GitHub login and choose the person from the list that appears, choose a period or a last day, and enter a reason. The person gets a mail and accepts the code of conduct at their next sign-in; only then does Lanyard send the GitHub invitation.

**Waiting for acceptance** lists the grants that are not accepted yet. **Cancel grant** withdraws one. A grant lapses if it is not accepted within 30 days or before its end date, and you get a mail.

## Pause requests

The **Accept access requests** switch in **Project settings** controls new requests. Pausing intake keeps existing memberships in place. A project also closes if it loses its verified installation, ready teams, or last active maintainer.

## Mails

Lanyard mails active maintainers of a project, or its org admins while it has no maintainer, about every new request and extension request, and on Mondays a digest of the memberships that end within 14 days. You get a mail 14 and 3 days before your own appointment ends. Choose which mails you get under your name → **Email settings**.

## Audit log

**Manage → Audit log** lists who changed what in your projects: requests, decisions, revocations, grants, extensions and GitHub changes. Search and filter by action and date, and export the filtered list as CSV or JSON. You see the log only while your appointment is active.

## GitHub failures and appointment expiry

Lanyard emails active maintainers when GitHub changes fail for their projects. The email names the affected project and operation. Contact a platform admin if the error mentions the installation or a missing team. Lanyard retries eligible failures daily.

The **Maintainers** page shows your appointment end date. Ask a platform admin or an org admin to renew it before expiry if you need to keep reviewing requests.
