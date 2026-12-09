# Feature Specification: TUM ID lookup while typing

**Feature Branch**: `feat/tum-id-lookup`

**Created**: 2026-12-09

**Status**: Built 2026-12-09

**Input**: The owner asked for a dropdown under every TUM ID field: while typing, the people the TUM ID matches appear, looked up in the TUM directory (LDAP), so the person doing it sees that the person exists and that the search works.

---

## Summary

`GET /api/projects/{id}/maintainer-candidates?q=` (org admins of the project's org and platform admins, like appointing) lists up to ten people whose TUM ID, name or email matches the text: Lanyard's users, and the people of the TUM directory when `lanyard.ldap.url` is set. The **Maintainers** page shows them in a list under the **TUM ID** field while typing. The direct grant dialog (spec 014) uses the same list for its returning people.

## User Scenarios & Testing *(mandatory)*

### User Story 1 — See whom a TUM ID belongs to (Priority: P1)

1. **Given** the directory knows `ge28dih`, **When** an admin types `ge28` into **TUM ID**, **Then** a list under the field shows *Benjamin Sebastian Schmitz*, `ge28dih · benjamin.schmitz@tum.de`, within a moment of the last keystroke.
2. **When** they choose the person with the mouse or with the arrow keys and Enter, **Then** the field holds `ge28dih`, the list closes, and the hint names the chosen person. Enter does not submit the form while the list is open.
3. **Given** a Lanyard user with a linked GitHub account, **Then** their GitHub login appears too.
4. **Given** the person already maintains the project, or is the admin themself, **Then** they are listed as *Already a maintainer* or *You cannot appoint yourself* and cannot be chosen.
5. **Given** nobody matches, **Then** the list says so, and the TUM ID can still be appointed (a placeholder, as before).

### Edge Cases

- Fewer than two characters: nothing is searched. Whitespace separates words; every word must start the TUM ID, first name, last name or email (directory) or be contained in the TUM ID, name or GitHub login (Lanyard).
- The directory is not configured: Lanyard's users only, and the list says the TUM directory is not connected (`directory: NOT_CONFIGURED`). The directory fails or times out (3 s): Lanyard's users only, with a note (`UNAVAILABLE`); the server logs a warning.
- Placeholders without a name get the directory's name and email in the list; nothing from the directory is stored.
- Anyone but those who appoint: `403`. Unknown project: `404`.

## Requirements *(mandatory)*

- **FR-001**: Only those who may appoint in the project MUST search, because the directory returns names and email addresses.
- **FR-002**: The lookup MUST escape LDAP filter characters and MUST be read-only; it MUST NOT create accounts.
- **FR-003**: A failing directory MUST NOT fail the lookup.
- **FR-004**: The field MUST follow the ARIA combobox pattern (listbox, active option, live status) and pass axe in light, dark and phone layouts.

## Configuration

`lanyard.ldap.url`, `lanyard.ldap.base`, `lanyard.ldap.bind-dn` and the `ldap-password` secret; `lanyard.ldap.attributes.*` default to the TUM directory's `uid`, `imVorname`, `sn` and `imHauptEMail`. See the [deployment guide](../../docs/admin/deployment.md).

## Written back

Not yet: REQUIREMENTS.md and DESIGN.md section 6.2 (endpoint) in Outline need this endpoint and the TUM directory connection.
