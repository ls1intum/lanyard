# Research: Access Request and Approval (C3)

**Feature**: `specs/005-access-request`
**Date**: 2026-11-27

---

## R1 — Proving which conduct text was accepted

**Decision**: The server sanitizes the fetched page, stores the result and its SHA-256 hash, and serves both. The client sends back the hash of the text it showed. The server accepts the request only if the hash is the current one and stores the source URL and the hash with the grant, not the text.

**Rationale**: DD-10 and COC-4: proves the version without archiving texts, and refuses acceptance of stale text. Hashing the sanitized HTML (not the raw page) means a change that the person could not see does not invalidate their acceptance.

**Alternatives considered**: storing every version of the text (COC-4 says no archive); a version number from the page (the page has none).

---

## R2 — Fetching an external page safely

**Decision**: HTTPS only; no credentials; 10-second timeout; 1 MB limit; redirects followed only to HTTPS addresses; the result sanitized with an allow-list (headings, paragraphs, lists, links with `rel="noopener noreferrer"`, emphasis, code); no scripts, styles, images or iframes. Fetched at start and hourly; a failure keeps the last copy.

**Rationale**: DD-9 and DESIGN.md section 10. A page outside Lanyard's control is rendered inside Lanyard, so it is treated as untrusted.

---

## R3 — One transaction per decision

**Decision**: Approval locks the grant row, checks its state, and in the same transaction writes the grant, the membership, the `ADD_MEMBER` task, the cancellation of a pending `REMOVE_FROM_ORG`, and the audit event.

**Rationale**: DESIGN.md section 5: "Every state change that needs an effect in a connected system writes the change and its ProvisioningTask in one transaction." Locking the grant gives the "first decision wins" of US3, scenario 5.

---

## R4 — The 12 months start when the person joins

**Decision**: The grant stores `duration = P12M` and no end date. The membership's `endsAt` stays empty until the `ADDED` or `JOINED` outcome; then `endsAt = startsAt + P12M` (spec 004, `MembershipLifecycle.start`).

**Rationale**: DD-6, confirmed by the owner on 2026-11-27: a person who accepts the invitation late loses no time. This replaced the earlier rule "12 months from the approval"; the last two places that still said so (PROJECT_LAYOUT.md section 6, row C3, and TIMELINE.md) were corrected on 2026-11-27.

---

## R5 — Who may decide

**Decision**: `canDecide(user, project)` is true when the user holds an `ACTIVE` maintainer membership in the project and is not the grantee. The platform admin role is not consulted. Org admins would pass too; they come after the MVP.

**Rationale**: REQ-3 and ORG-7. A `PROVISIONING` maintainer (not yet in the team) cannot decide yet, which matches "active maintainer" in the open-for-requests rule.

---

## R6 — The picture on the review page

**Decision**: The client shows `https://avatars.githubusercontent.com/u/<githubId>` and links to `https://github.com/<login>`. Lanyard stores and proxies nothing.

**Rationale**: DD-11 and ACC-4; the content security policy of spec 002 already allows the host.
