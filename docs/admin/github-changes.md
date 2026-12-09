---
title: How Lanyard changes GitHub
sidebar_position: 3
---

# How Lanyard changes GitHub

Lanyard makes every change on GitHub through its [GitHub App](./github-app.md). A decision in Lanyard, such as an approved request or an appointment that ends, queues a change. A background worker carries out queued changes in order, retries them when GitHub fails, and tells people when a change cannot be made.

## Project teams

When a platform admin [creates a project](./projects.md#create-a-project), Lanyard creates two teams in the organization:

| Team | Default name | Role on the mapped repositories | Members |
| --- | --- | --- | --- |
| Developers | `<project>-developers` | **Write** (`push`) | People with active access to the project |
| Maintainers | `<project>-maintainers` | **Maintain** | The project's active maintainers |

Both teams are visible to all organization members. Lanyard marks each team it creates with `(managed by Lanyard)` and the project's ID in the team description. Lanyard never takes over a team it did not create: if a team with the chosen name exists without that marker, choose another name. The preview names every team that already exists, so you can fix both names at once.

Lanyard adds people to its teams as ordinary team members, never as team maintainers, so nobody can change a team's members on GitHub. Mapping or unmapping a repository adds or removes the role of both teams on that repository.

## Giving access

When a maintainer approves a request or a platform admin appoints a maintainer, Lanyard adds the person to the matching team. A maintainer appointed before linking GitHub is added once they link their account.

- **The person is already in the organization:** Lanyard adds them to the team, and access starts at once.
- **The person is not in the organization:** Lanyard invites them to the organization and the team in one invitation. GitHub emails the invitation. Access starts when the person accepts it.

Lanyard identifies people by their numeric GitHub user ID, so a renamed GitHub account keeps its access. A membership becomes active when the person is in the team. For a developer, the 12 months of access count from that day, so a late acceptance costs no time.

Lanyard checks pending invitations every 15 minutes, and right away when GitHub reports a new organization member. An invitation that is not accepted within 7 days ends the membership.

## Ending access

When a membership ends, because it expired, was revoked, the person was offboarded, or the person's maintainer appointment ended, Lanyard:

1. Removes the person from the project's team, or cancels their invitation if it is still pending.
2. Removes the person from the organization if they have no other pending or active membership in it and the organization cleans up automatically, see [Organization cleanup](./org-admins.md#organization-cleanup). This also removes them from every other team and repository of the organization. Offboarding always removes them.

Lanyard never removes an organization owner. If an owner's last membership ends, Lanyard skips the removal and emails the platform admins, because owners keep full access to the organization anyway.

Lanyard checks for expired memberships every hour. An end date means the end of that day in Europe/Berlin.

## Retries and failure mail

If GitHub cannot be reached or answers with an error, the worker tries the change again after 1, 2, 4, 8, 16 and 32 minutes. A change fails earlier when retrying cannot help, for example when the GitHub account was deleted or the project team is missing.

To check that mail reaches you, select **Send test mail** under **Manage → Organizations**. Every 15 minutes, Lanyard emails the platform admins and the project's active maintainers about changes that failed. Each mail names the person, the organization, the team, and GitHub's last error. Every day at 02:00 Europe/Berlin, Lanyard queues all failed changes again, except those for deleted GitHub accounts, so a problem that has been fixed clears itself.

Changes for an organization wait without using up retries while its [installation has a problem](./github-app.md#fix-an-installation-problem) or GitHub's rate limit is reached.

### See failed and retrying changes

**Manage → GitHub changes** lists the changes that failed or are being retried, newest first. Choose **Show** to list only failed, retrying, queued or done changes, or all of them. For each change, the page shows:

- What Lanyard tried to do, and for which project, organization, team or repository and GitHub account.
- Its state. A failed change names why it stopped: the GitHub account is gone, the team is missing, GitHub refused it, or all retries were used up.
- The failed attempts. A retrying change shows how many of its 7 attempts it has used and when the next one starts. A change that waits for an installation problem or a rate limit also shows as retrying.
- GitHub's last error, when the change failed, when Lanyard queued it again and when the failure mail went out.

The counts at the top cover all changes, not only the current page.

## Rate limits

Lanyard stays below GitHub's limits by itself:

- It makes at most four requests at once for each installation, and only one change at a time, with a pause of one second between changes.
- It pauses an installation before its hourly request quota runs out, and waits as long as GitHub asks after a rate-limit response.
- If GitHub refuses an invitation because the organization reached its daily invitation limit, Lanyard tries again after midnight in Europe/Berlin. GitHub allows 50 invitations a day for organizations on the free plan that are less than a month old, and 500 otherwise.

## Security

- **Least privilege per change.** For each kind of change, Lanyard asks GitHub for a short-lived token that carries only the permissions that change needs. Only team setup and repository changes get the repository administration permission, and a repository change gets a token for that one repository. Tokens stay in memory and expire within an hour.
- **Linking GitHub reveals only identity.** When a person links GitHub, they choose their account in GitHub's account picker. Lanyard reads their user ID and login, and then revokes the token at once. A link is permanent: it is only removed when the user is deleted, and one GitHub account can be linked to only one TUM account.
- **Verified webhooks.** Lanyard accepts a webhook only with a valid signature from the webhook secret, processes each delivery once, and ignores deliveries for installations it does not manage.
- **Audit.** GitHub's audit log shows the App's actions as `<app-name>[bot]`. Lanyard's audit log records the decision behind each change.

## Limits

Access that bypasses Lanyard, such as direct collaborators, outside collaborators, other teams, or the organization's base permission, is only removed once an org admin switches [access checks](./org-admins.md#access-checks) from dry run to enforcing. Until then, Lanyard only reports it. Lanyard cannot change the base permission itself, and it never changes organization owners. Follow the [recommended organization settings](./github-app.md#recommended-organization-settings) to keep such access small.
