---
title: Platform admin guide
sidebar_position: 1
slug: /
---

# Platform admin guide

Sign in with a TUM account whose Keycloak access token has the `lanyard-admin` client role. **Manage → Organizations** is the starting point for platform administration.

| Task | Guide |
| --- | --- |
| Register the GitHub App or link a GitHub organization | [GitHub App and organizations](./github-app.md) |
| Understand what Lanyard does on GitHub, its retries, and its failure mail | [How Lanyard changes GitHub](./github-changes.md) |
| Create projects, map repositories, or appoint maintainers | [Projects and maintainers](./projects.md) |
| Configure, deploy, or troubleshoot the service | [Deploy and operate Lanyard](./deployment.md) |
| Connect external tooling to current project memberships | [Project members API](./project-members-api.md) |

A GitHub organization owner installs the App for their organization. A Lanyard platform admin verifies the installation and manages projects and appointments. Active project maintainers [decide access requests](/maintainer/) and control whether their projects accept new requests. Platform admins can read the review queue.
