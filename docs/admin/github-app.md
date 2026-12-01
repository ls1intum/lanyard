---
title: GitHub App and organizations
sidebar_position: 2
---

# GitHub App and organizations

Use the existing Lanyard GitHub App if your deployment already has one. For a new deployment, create a GitHub App under an AET-owned GitHub organization and give another team member access to manage it. Use the Lanyard **application host** for the following URLs.

| Setting | Value |
| --- | --- |
| Homepage URL | `https://<app-host>/about` |
| Callback URL | `https://<app-host>/github/callback` |
| Setup URL | `https://<app-host>/github/installed` |
| Webhook URL | `https://<app-host>/webhooks/github` |

Turn on **Expire user authorization tokens**, **Redirect on update**, **Active webhook**, and **SSL verification**. Leave **Request user authorization during installation** and **Device flow** off. In the installation scope, select **Any account** so other organizations can install the App.

Set these permissions:

| Scope | Permission | Level |
| --- | --- | --- |
| Organization | Members | Read and write |
| Repository | Administration | Read and write |
| Repository | Metadata | Read |

Subscribe to **Organization**, **Membership**, **Team**, **Member**, and **Repository** events. GitHub sends installation events automatically. Keep the App's client ID and slug for [deployment](./deployment.md). Generate a private key, a client secret, and a webhook signing secret, then save them as the corresponding deployment secret files.

## Link and install

1. In Lanyard, select **Manage → Organizations → Add organization**. Enter the GitHub organization login and link it.
2. Send the installation link on the organization page to one of its GitHub owners.
3. The owner opens the link, selects their organization, chooses **All repositories**, and accepts the requested permissions. An organization owner can complete this without a Lanyard account.
4. Select **Check installation** in Lanyard. Wait for **Ready** before creating projects.

## Fix an installation problem

On the organization page, check whether the App is installed on the correct organization, has access to **All repositories**, is unsuspended, and has the required permissions. Ask an organization owner to fix the GitHub settings and select **Check installation** again. Lanyard pauses queued changes while an installation is unusable.

Set the organization's base repository permission to **No permission** if access should come from project teams. Keep these teams out of GitHub team synchronization. GitHub organization owners retain their owner access when Lanyard memberships expire.
