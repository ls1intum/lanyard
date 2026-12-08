# Quickstart: Member Overview

**Feature**: `specs/009-member-overview`

## Prerequisites

`sandbox-org` with projects "Demo" (maintainer `maintainer1`, developers `student1` active, `student2` invitation sent) and "Other" (maintainer `maintainer2`, developer `student1`). `owner1` is org admin of `sandbox-org` (spec 007). `admin1` is platform admin.

## Scenario 1 — Project view (US1)

1. As `maintainer1`, open "Demo" → Members. **Expect**: `maintainer1` (maintainer, active), `student1` (active, end date), `student2` ("Invitation sent").
2. Call `GET /api/projects/{Other}/memberships` as `maintainer1`. **Expect**: `403`.

## Scenario 2 — Org and platform views (US2, US3)

1. As `owner1`, open `sandbox-org` → Members. **Expect**: five rows over both projects; `student1` twice; `owner1` in the "Org admins" block.
2. As `admin1`, open "All members" and filter by `sandbox-org`. **Expect**: the same five rows, no action buttons.

## Scenario 3 — Search and filter (US4)

1. Search for `student1`'s GitHub login. **Expect**: two rows.
2. Set "ends before" to the end date of `student1` in "Demo". **Expect**: that row first; reload the page and the filter stays.
