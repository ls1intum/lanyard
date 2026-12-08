---
title: GitHub App and organizations
sidebar_position: 2
---

# GitHub App and organizations

Lanyard uses one GitHub App for two jobs: it links each person's TUM account to their GitHub account, and it manages the project teams and invitations in every GitHub organization that installs it. Lanyard never uses a person's GitHub credentials to change GitHub.

This page covers registering the App, linking an organization, and keeping its installation healthy. [How Lanyard changes GitHub](./github-changes.md) explains what the App does after that.

## Register the App

Skip this section if your deployment already has an App. Register a separate App for each deployment, for example one for staging and one for production, so tests never touch real organizations.

Register the App under an AET-owned GitHub organization, never under a personal account. Make sure at least two people can manage it: an organization owner, plus someone with the **App manager** role.

In the organization settings, open **Developer settings → GitHub Apps → New GitHub App** and enter these values. `<app-host>` is the public host name of your Lanyard deployment.

| Setting | Value |
| --- | --- |
| GitHub App name | A recognizable name, for example `lanyard-aet`. GitHub shows its actions as `<name>[bot]` in each organization's audit log. |
| Homepage URL | `https://<app-host>/about` |
| Callback URL | `https://<app-host>/github/callback` |
| Expire user authorization tokens | On |
| Request user authorization (OAuth) during installation | Off. The organization owner who installs the App may not have a Lanyard account. |
| Enable Device Flow | Off |
| Setup URL | `https://<app-host>/github/installed` |
| Redirect on update | On |
| Webhook | Active |
| Webhook URL | `https://<app-host>/webhooks/github` |
| Webhook secret | A random value of at least 32 bytes |
| SSL verification | On |
| Where can this GitHub App be installed? | **Any account**, so that other organizations can install it. Lanyard ignores installations on organizations it does not know. |

### Permissions

Request exactly these permissions and no account permissions:

| Scope | Permission | Level | Lanyard uses it to |
| --- | --- | --- | --- |
| Organization | Members | Read and write | Create project teams, invite people to the organization and its teams, cancel invitations, and remove people from teams and the organization |
| Repository | Administration | Read and write | Give the project teams their role on the mapped repositories, and take it away again |
| Repository | Metadata | Read-only | List the organization's repositories |

The App cannot read or change code, issues, pull requests, workflows or secrets. When a person links their GitHub account, the App only learns their GitHub user ID and login, because it asks for no account permissions.

### Events

Subscribe to **Organization** and **Repository**. GitHub always sends the installation events. Lanyard uses them to:

| Event | What Lanyard does |
| --- | --- |
| Installation, installation repositories | Checks the organization's installation again |
| Organization: member added | Checks pending invitations right away instead of waiting for the next 15-minute check |
| Organization: renamed | Updates the organization's name |
| Repository: renamed | Updates the repository's name |

### Keys and secrets

After you register the App:

1. Note the **Client ID** and the App's slug, the last part of its public URL `https://github.com/apps/<slug>`. Set them as `LANYARD_GITHUB_CLIENT_ID` and `LANYARD_GITHUB_APP_SLUG` in the [deployment](./deployment.md#set-the-compose-environment).
2. Generate a client secret and save it as `deploy/secrets/github-app-client-secret`.
3. Generate a private key and save the downloaded PEM file as `deploy/secrets/github-app-private-key`.
4. Save the webhook secret as `deploy/secrets/github-webhook-secret`.

Lanyard reads one value for each secret. To rotate a secret:

- **Private key:** generate a new key, replace the file, restart the application server, then delete the old key in the App settings.
- **Client secret:** the same way. GitHub keeps both client secrets valid until you delete one.
- **Webhook secret:** change it in the App settings and on the server at the same time. Deliveries signed with the old secret fail until the server restarts with the new one, and GitHub does not resend them by itself. [Redeliver them](#redeliver-webhooks) afterwards.

Rotate the private key whenever someone who had access to it leaves. A leaked key lets anyone act as the App in every organization that installed it.

## Link an organization

1. In Lanyard, select **Manage → Organizations → Add organization**, enter the GitHub organization's login, and link it.
2. Open the new organization and send the installation link and the instructions on that page to one of the organization's GitHub owners. The owner does not need a Lanyard account. If someone who is not an owner opens the link, GitHub asks the owners to approve the installation.
3. The owner selects the organization, chooses **All repositories**, and accepts the permissions. GitHub then shows them a Lanyard page that says the installation was received.
4. Lanyard checks the installation as soon as GitHub reports it. You can also select **Check installation** on the organization page at any time.
5. Wait until the organization is **Ready**. You can only create projects in a **Ready** organization.

### What Lanyard checks

A new organization shows **Waiting for installation** until a check succeeds. Each check that fails shows its message on the organization page:

| Check | Message when it fails |
| --- | --- |
| The App is installed on this organization | GitHub does not report an installation. |
| The installation belongs to this organization, and not to a user account or another organization | GitHub reports an installation for a different account. |
| The installation is not suspended | The GitHub App installation is suspended. |
| The installation has access to all repositories | The GitHub App must have access to all repositories. |
| The installation has every permission listed above | The GitHub App installation is missing required permissions. |

## Fix an installation problem

If a check fails, the organization shows **Problem** with the reason. Lanyard pauses all GitHub changes for the organization until the installation works again. Queued changes are kept, and none of their retries are used up while they wait. If the organization was **Ready** before, Lanyard emails the platform admins.

Ask an organization owner to fix the cause on GitHub under **Settings → GitHub Apps → Configure**:

- **No installation:** install the App again with the link from the organization page.
- **Different account:** make sure the organization with the login shown in Lanyard is the one that installed the App.
- **Suspended:** unsuspend the App.
- **Not all repositories:** switch **Repository access** to **All repositories**.
- **Missing permissions:** approve the App's permission request. GitHub keeps the old permissions until an owner approves the new ones.

GitHub reports these changes to Lanyard, which checks the installation again. If the status does not change, select **Check installation**.

## Remove an organization

Remove an organization when Lanyard should no longer manage it. Removing changes nothing on GitHub.

1. Open the organization under **Manage → Organizations** and select **Remove organization**.
2. Review the number of projects and of people with access whose Lanyard records are deleted.
3. Select **Remove organization**.

Lanyard deletes the organization, its projects, their requests and memberships, legacy exemptions and access check results. People keep their access on GitHub, and teams and repository roles stay as they are. Lanyard cancels the organization's queued GitHub changes and no longer ends anyone's access there, so review the organization's members on GitHub yourself. The audit log keeps what happened. To stop GitHub from sending events, ask an organization owner to uninstall the App. You can link the organization again later; it then starts without projects.

## Recommended organization settings

Lanyard grants access through teams. Ask the organization owners to set up the organization so that access outside Lanyard stays small:

- Set the base permission for organization members to **No permission**. Otherwise every organization member can read every repository, whatever their project.
- Keep the number of owners small. Owners have full access to every repository, and Lanyard never removes or changes an owner.
- Do not connect the project teams to an identity provider through team synchronization. GitHub then refuses team changes through the API.
- Do not give people access to the mapped repositories directly or through other teams. Lanyard does not check for such access yet.

## Redeliver webhooks

If the application server was unreachable, GitHub does not resend failed deliveries. Open the App settings, select **Advanced → Recent Deliveries**, and redeliver the failed ones. GitHub keeps deliveries for three days. Lanyard ignores a delivery it has already processed, so redelivering one twice does no harm.

Missed deliveries rarely matter: Lanyard checks pending invitations every 15 minutes, and **Check installation** checks the installation again.
