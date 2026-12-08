# Feature Specification: Unlinking a wrongly linked GitHub account (ACC-3)

**Feature Branch**: `feature/unlink-github`

**Created**: 2026-12-08

**Status**: Built 2026-12-08

**Input**: REQUIREMENTS.md ACC-3, changed on 2026-12-08: a platform admin may remove a wrong link. The owner decided that unlinking is refused while the person has open access; the admin offboards first (spec 012).

---

## Summary

`DELETE /api/users/{id}/github` (platform admins) removes the person's GitHub link and their picture confirmation. Nothing changes on GitHub. The person links an account and confirms its picture again at the next sign-in, and the unlinked GitHub account can be linked by another person.

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Fix a wrong link (Priority: P1)

1. **Given** a person with a pending or active membership, a pending request or extension request, or a direct grant waiting for acceptance, **When** a platform admin unlinks, **Then** the server answers `409 open_access` and changes nothing.
2. **Given** the person was offboarded, **When** a platform admin unlinks, **Then** the link and the picture confirmation are removed (`204`), and the audit log records `GITHUB_UNLINKED` with the old GitHub ID and login.
3. **Then** `GET /api/me` shows no GitHub account and setup asks for a link.

### Edge Cases

- Unlinking yourself: `409 own_unlink`. A person without a link: `409 not_linked`. Unknown person: `404`. Anyone but a platform admin: `403`.
- Removals queued by the offboarding carry the old GitHub ID and still run.

## Requirements *(mandatory)*

- **FR-001**: Only platform admins MUST unlink, and never themselves.
- **FR-002**: Unlinking MUST be refused while the person has open access (memberships of either role, pending requests, waiting direct grants).
- **FR-003**: Unlinking MUST NOT queue GitHub changes and MUST reset the picture confirmation.

## Written back

On 2026-12-08: REQUIREMENTS.md ACC-3; DESIGN.md section 6.2 (endpoint) and DD-40.
