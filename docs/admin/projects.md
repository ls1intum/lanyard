---
title: Projects and maintainers
sidebar_position: 4
---

# Projects and maintainers

## Create a project

1. Open a **Ready** organization and select **New project**.
2. Enter the project name and a description users will recognize. Select the GitHub repositories to map.
3. Choose team names or use the suggested names. Project teams are top-level teams on GitHub.
4. Select **Preview setup**. Review warnings about repositories mapped in another project and resolve any team name conflicts. Then select **Create project**.

Lanyard creates a developers team with **Push** access and a maintainers team with **Maintain** access to the mapped repositories. Track setup in **Project settings**. A project accepts requests when its GitHub App installation is verified, teams and repository roles are ready, an active maintainer or a linked org admin can decide, and intake is enabled.

## Change repositories

Open **Project settings → Repository mapping**, update the selection, and select **Preview changes**. Review the repositories being added or removed and the number of people who could lose access. Select **Apply changes** to queue the updates to both teams.

## Appoint or renew a maintainer

1. Open the project's **Maintainers** page.
2. Type the person's TUM ID or name. While you type, Lanyard lists the matching people from the TUM directory and from its own users, with their TUM ID and email address. Choose the right person, or keep typing a TUM ID the list does not show. People who already maintain the project are shown but cannot be chosen. Choose an end date after today and within 12 months.
3. Select **Appoint maintainer**. The person can sign in and link GitHub after you appoint them.
4. Check the appointment status. It becomes **Active** when the person joins the GitHub team.

Use **Renew** to change the end date and **Remove** to end the appointment and queue team removal. Org admins of the project's organization can appoint, renew and remove maintainers too. Nobody renews or removes their own appointment. Appointment end dates run through the end of the displayed day in Europe/Berlin.

## Delete a project

Only platform admins delete projects. Deleting cannot be undone.

1. Open **Project settings** and select **Delete project**.
2. Review the number of people who lose access and the number of open requests that are cancelled.
3. Choose whether to delete the project's two GitHub teams as well. Without this option the teams stay on GitHub, empty but with their repository roles.
4. Select **Delete project**.

Lanyard ends every developer and maintainer membership, cancels open requests and direct grants, and queues the removal of each person from the project's teams. People without another membership in the organization are also removed from the organization, according to its cleanup mode. If you chose it, Lanyard also deletes both teams; removing a person from a deleted team counts as done. The project, its requests and its memberships are then removed from Lanyard; the audit log keeps what happened.
