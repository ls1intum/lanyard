# Implementation Plan: Notifications

**Spec**: [spec.md](spec.md) · Migrations `017_identity_offboarding_notifications.xml`, `018_access_phase_two.xml`, `019_platform_mail_outbox.xml`

- **Platform**: `mail_outbox` (id, recipient, subject, body, created_at, next_attempt_at, attempts, sent_at, last_error); `MailOutbox.queue(Message)`; `MailOutboxJob` sends due rows every minute through `Notifier`.
- **Identity**: `notification_preference (user_id, kind, enabled)`; `NotificationKind` in `UserDirectory`; `UserDirectory.recipients(ids, kind)` filters by preference and email; `emailSettings(user)`, `setEmailSettings(user, map)`.
- **Access Management**: `Notifications` composes and queues the mails of the table; `ReminderJob` (daily 07:00) with `membership_reminder (membership_id, reminder)` to send once; `DigestJob` (Mondays 08:00); hooks in request, extension, decisions, revoke, direct grant, lapse, maintainer end.
- **API**: `GET`, `PUT /api/me/email-settings`.
- **Web client**: **Email settings** page in the user menu.
