# Feature Specification: Data retention for mails and inactive accounts

**Feature Branch**: `feature/data-retention`

**Created**: 2026-12-09

**Status**: Built 2026-12-09

**Input**: The owner decided on 2026-12-09, for the privacy policy: mails are deleted after 30 days. An account is deleted one year after the person's last access ended, together with all audit events about it. Implements the account part of DD-28 and changes DD-41 (the audit log is append-only).

---

## Summary

Nightly jobs delete personal data. `mail-retention` (04:45 Europe/Berlin) deletes sent and dropped mails 30 days after they were queued; `failure-report-retention` and `admin-alert-retention` (04:45) delete failure report recipients and sent admin alerts after 30 days. `account-retention` (05:00 Europe/Berlin) deletes each account that has been inactive for a year, with everything that refers to it. `exemption-retention` (05:10) deletes exemptions a year after they ended, and `audit-retention` (05:15) removes GitHub people without a Lanyard account from audit events after a year.

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Mails are not kept (Priority: P1)

1. **Given** a mail that was queued more than 30 days ago and has been sent or dropped, **When** the job runs, **Then** the mail is deleted.
2. **Given** a mail queued less than 30 days ago, or one still waiting for delivery, **Then** it is kept.

### User Story 2 — Inactive accounts are deleted (Priority: P1)

1. **Given** a person who has not signed in for a year, has no pending or active membership of either role, no pending request or extension request and no direct grant waiting for acceptance, and whose last membership ended and last request or grant was decided more than a year ago, **When** the job runs, **Then** the account is deleted.
2. **Then** the deletion takes the TUM account, the GitHub link, the email settings, all grants, memberships, reminders and code-of-conduct acceptances, and the provisioning tasks of those memberships.
3. **Then** the audit events about the person (`affected_user_id`) are deleted. In events about others in which the person acted, the actor is removed, so maintainers still see the decision and the web client shows "Someone".
4. **Then** a later sign-in creates a new account, and the GitHub account can be linked again.

### Edge Cases

- A placeholder (appointed or granted but never signed in) counts from the end of its last membership or the decision on its last grant.
- A person whose membership still has a pending or failed GitHub task is kept until the task is done.
- Platform admins and org owners are deleted like anyone else. Their rights come from Keycloak and GitHub, so a later sign-in restores them.
- Each account is deleted in its own transaction under the account lock, so a sign-in or a new request during the run keeps the account.
- The job records no audit event and logs only the account ID (spec 002 NFR Privacy).

## Requirements *(mandatory)*

- **FR-001**: Sent and dropped mails MUST be deleted 30 days after they were queued. The recipients of failure reports (`failure_recipient`) MUST be deleted 30 days after the failure, by the nightly `failure-report-retention` job (04:45 Europe/Berlin).
- **FR-002**: An account MUST be deleted when the person has no open access and neither signed in nor had a membership or grant activity in the last year.
- **FR-003**: Deleting an account MUST delete the account, its GitHub link and email settings, its grants, memberships and their provisioning tasks.
- **FR-004**: Deleting an account MUST delete the audit events about the person and remove the person as actor from the remaining events.
- **FR-005**: An exemption MUST be deleted one year after it was ended or its last day passed (`exemption-retention`, 05:10 Europe/Berlin).
- **FR-006**: An admin alert MUST be deleted 30 days after it was sent; an alert not sent yet is kept (`admin-alert-retention`, 04:45 Europe/Berlin). Each alert key names one task, day or moment, so a deleted alert is never sent again.
- **FR-007**: Audit events without an affected user that name a GitHub person MUST be anonymized one year after they occurred (`audit-retention`, 05:15 Europe/Berlin): the subject `USER:<id>:<login or name>` of review, cleanup list and exemption events and the login of `ORG_ADMIN_ADDED` and `ORG_ADMIN_REMOVED` become `USER (anonymized)`; exemption and org admin events lose their details (the reason or the GitHub ID). Action, time, actor and organization stay. Events about teams are not changed.

## Not covered

- Other people's records keep the deleted person's ID as a dangling reference, and it no longer resolves to a name: `access_grant.decided_by`, `legacy_exemption.created_by` and `reconciliation_run.started_by`.
- Within the first year, audit events without an affected user still name the GitHub person (FR-007).
- Exemptions, admin alerts and audit events about a team can contain free text (an exemption reason, a team name) that mentions a person; they are not searched for names.

## Written back

2026-12-09: DESIGN.md in Outline — DD-28 and DD-41 rewritten; the retention job row, `AuditEvent` in section 7.5, deleting a user in section 8.6 and the personal data row in section 10 follow.
