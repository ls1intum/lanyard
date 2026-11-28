# Research: Expiry, Daily Retry and Error Mails (C4)

**Feature**: `specs/006-expiry-and-retry`
**Date**: 2026-11-27

---

## R1 — Selecting what is due

**Decision**:

```sql
SELECT id FROM membership
WHERE status IN ('ACTIVE', 'PROVISIONING')
  AND ends_at IS NOT NULL AND ends_at <= :now
ORDER BY ends_at
LIMIT 100
```

repeated until empty; each membership is ended in its own transaction, which locks the row and checks the state again.

**Rationale**: DESIGN.md section 8.3: "Because the state change and the tasks are written together, the next run does not select the membership again." One transaction per membership keeps a failure on one from blocking the others. A developer membership in `PROVISIONING` has no `ends_at` (it is set when the person joins), so only maintainer appointments that never started are caught by the `PROVISIONING` branch.

---

## R2 — The org exit at expiry

**Decision**: The end routine of spec 004 decides it (research.md R5 there). Expiry adds nothing of its own.

**Rationale**: One place decides whether a person still needs the org (DD-34), so expiry, removal of a maintainer and, later, revoke and offboarding behave the same.

---

## R3 — Re-queue once a day, report every 15 minutes

**Decision**: Two jobs. The re-queue job (02:00 Europe/Berlin) sets `FAILED` → `PENDING` with `attempts = 0` and `last_requeued_at = now`. The failure report job (every 15 minutes) mails failures whose `last_reported_at` is empty or older than their last failure, and then sets `last_reported_at`.

**Rationale**: NFR Reliability asks for a daily retry and a report "every daily check … again until a person has fixed the cause". A report every 15 minutes gives the first message quickly; grouping per recipient keeps an outage from flooding inboxes (OD-602).

**Alternatives considered**: one mail per failed task at once (hundreds of mails in an outage); only a daily summary (a failed removal would wait up to a day to be noticed).

---

## R4 — Which failures are not re-queued

**Decision**: Not re-queued: `USER_GONE` (the account no longer exists; the membership has ended), and tasks cancelled by their owner (an addition whose membership ended; the end routine cancels pending and failed additions).

**Rationale**: Re-queuing what can never succeed or is no longer wanted would mail the same error every day for nothing, or worse, add someone whose membership has ended.

---

## R5 — Recipients

**Decision**: Platform admins are the users whose last sign-in carried `lanyard-admin` (DD-29) and who have an email. Maintainers are the users with an `ACTIVE` maintainer membership in the task's project. Addresses come from `UserDirectory`; `Notifier` gets them from the caller (DESIGN.md section 5).

**Rationale**: Lanyard cannot ask Keycloak who holds a role (DD-29). Maintainers need the failures of their own projects (REQ-6); platform admins need all of them.

---

## R6 — Mail through the TUM relay

**Decision**: Spring's `JavaMailSender` with SMTP and STARTTLS to the TUM relay, sender from `lanyard.mail.from`, password as the secret file `mail-password`. Plain-text mails in English; the subject starts with "[Lanyard]".

**Rationale**: DD-17. Plain text renders everywhere and carries no tracking. English matches the client (PROJECT_LAYOUT.md section 3, "Translations").
