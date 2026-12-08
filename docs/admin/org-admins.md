---
title: Org admins, members and access checks
sidebar_position: 5
---

# Org admins, members and access checks

## Org admins

The owners of a linked GitHub organization are its org admins. Lanyard reads the owners from GitHub when the installation is verified, every night, and a few minutes after GitHub reports a membership change. Lanyard never makes, changes or removes an owner.

An owner who links the same GitHub account in Lanyard sees **Manage → Your organizations**. There they can:

- decide requests and switch requests on and off in every project of the organization, without a maintainer appointment;
- appoint, renew and remove maintainers, within the same 12-month limit as platform admins;
- list the members of the organization's projects, revoke developer access, extend it and grant it directly;
- run access checks, switch enforcement on and choose how people leave the organization;
- read the audit log of the organization.

An org admin cannot request developer access in their own organization: owners already have access to every repository.

Platform admins see the owners on the organization's page, with their Lanyard name and TUM ID where linked, and the time of the last read. Select **Read owners now** after changing owners on GitHub. If the owners cannot be read for 24 hours, org admins lose their rights in Lanyard until a read succeeds, and platform admins receive a warning mail.

## Members

**Members** on a project, **Members** on an organization, and **Manage → All members** for platform admins list the memberships with name, TUM ID, GitHub login, project, role, state and end date. Search by TUM ID, GitHub login or name; filter by role, state, project and end date. The list shows invited and active members by default; choose **Ended** to see ended memberships. Org admins and platform admins can **Revoke** a developer's access from every list; maintainers and org admins can also **Extend** it and **Grant access** on a project's list, see [Review access requests](/maintainer/).

## Organization cleanup

**Access checks** on the organization shows how people leave the organization once their last membership ends:

- **Automatic** (the default): Lanyard removes them from the organization at once. Enforcing checks also remove people without a membership whom Lanyard managed before.
- **Manual**: people stay in the organization. They appear under **People without a membership** with **Managed before** or **Never managed**. An org admin selects people there and selects **Remove from organization**.

The list comes from the latest check; start a dry run to refresh it. Owners never appear. Switching to automatic shows how many people the next enforcing check would remove. Offboarding always removes a person from the organization, whatever the mode.

## Access checks

Access checks make Lanyard the only way to get access to the repositories of an organization. Every organization starts in **dry run**: Lanyard checks it every night and after changes on GitHub, lists what it would change, and changes nothing. Open **Access checks** on the organization to see the findings. Org admins and platform admins can **Start dry run** at any time.

Once an org admin switches enforcement on, every check:

- deletes every team that is not a project's developers or maintainers team, with its child teams;
- removes direct and outside collaborators and cancels repository invitations and organization invitations that Lanyard did not send;
- gives each mapped repository exactly the project teams with their fixed roles, and removes all access from repositories that no project maps;
- adds and removes project team members to match Lanyard's memberships.

Owners are never changed. Removing a collaborator also deletes their private fork of that repository. References to deleted teams, for example in CODEOWNERS or rulesets, stop working.

To switch enforcement on, an org admin needs a completed dry run from the last 24 hours. The switch shows what that dry run found. Lanyard refuses the switch while the organization's base permission is above **No permission**; change it in the organization's member privileges on GitHub first, because the GitHub App cannot change it. Switching back to dry run cancels changes that have not started.

### Exemptions

Org admins can add a **legacy exemption** for a team or a person, with a reason and a last day at most 12 months ahead. An exempted team keeps its members and repository roles; an exempted person keeps their direct and outside-collaborator access. An exempted team also keeps the teams above it, because GitHub deletes child teams with their parent; their other child teams are still deleted. An exemption does not keep anyone in the organization. Exemptions that end within 14 days are highlighted. When an exemption ends, the next check treats the team or access as unknown.

To leave a project's own teams as they are, for example because a team holds a bot, an org admin switches off **Correct this project's teams in access checks** in the project's settings. All other access on the same repositories is still checked.
