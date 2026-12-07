# Quickstart: Org Admins from GitHub Owners

**Feature**: `specs/007-org-admins`

## Prerequisites

`sandbox-org` is linked and `READY`, with project "Demo" (no maintainer appointed), and `student1` has an open request there. On GitHub, `octo-owner1` is an owner of `sandbox-org`. `owner1` has signed in to Lanyard but has not linked GitHub yet.

## Scenario 1 — Owner list (US1, US4)

1. As `admin1`, open `sandbox-org` and press "Read owners now".
2. **Expect**: `octo-owner1` is listed as "not in Lanyard"; audit `ORG_ADMIN_ADDED`.
3. As `owner1`, link `octo-owner1`. **Expect**: `GET /api/me` lists `sandbox-org` under `orgAdminOf`, and the owner list now shows `owner1`'s name and TUM ID.

## Scenario 2 — Deciding as org admin (US2)

1. **Expect**: "Demo" is open for requests, although it has no maintainer.
2. As `owner1`, open "Demo" → Requests and approve `student1`'s request with the picture confirmed.
3. **Expect**: the request is approved with `owner1` as `decidedBy`; `student1` is invited as usual.
4. As `owner1`, request access to "Demo". **Expect**: `409 already_has_access`.

## Scenario 3 — Appointments (US3)

1. As `owner1`, appoint `maintainer2` in "Demo" until a date 6 months ahead. **Expect**: stored; `maintainer2` is queued for the maintainers team.
2. As `maintainer2`, try to appoint someone. **Expect**: `403`.

## Scenario 4 — Losing ownership (US1)

1. On GitHub, change `octo-owner1` to member. Wait 5 minutes (webhook) or press "Read owners now".
2. **Expect**: audit `ORG_ADMIN_REMOVED`; `owner1` gets `403` on "Demo" → Requests; `orgAdminOf` is empty.
