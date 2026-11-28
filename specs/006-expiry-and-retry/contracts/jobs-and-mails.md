# Contract: Jobs and error mails

**Feature**: `specs/006-expiry-and-retry`

This spec adds no REST endpoints. Its contract is what the jobs do and what the mails say.

---

## Jobs

| Job | Module | Schedule (configuration) | Selects | Does |
|---|---|---|---|---|
| `expiry` | access | at start; `lanyard.jobs.expiry.cron` = every hour | `ACTIVE` or `PROVISIONING` memberships with `ends_at <= now` | ends each with `EXPIRED` through the end routine of spec 004 |
| `failed-task-requeue` | enforcement | `lanyard.jobs.requeue.cron` = 02:00 Europe/Berlin | `FAILED` tasks except `USER_GONE` | back to `PENDING`, attempts 0 |
| `failure-report` | enforcement | `lanyard.jobs.failure-report.interval` = 15 minutes | `FAILED` tasks not reported since their last failure | one mail per recipient; marks them reported |
| `admin-alerts` | enforcement | on events; conduct check daily | installation deleted or suspended, `SKIPPED_OWNER`, conduct not fetched for 24 h | one mail to the platform admins |

Every job runs under the `JobRunner` (advisory lock, `job_run` record). Every job is idempotent.

## Additions to `ProvisioningCommands`

```java
int requeueFailed(Instant now);                       // returns the number re-queued
List<FailedTaskView> unreportedFailures(int limit);   // with project ID, org login, GitHub login, type, last error, failedAt
void markReported(Collection<UUID> taskIds, Instant at);
```

## `Notifier`

```java
public interface Notifier {
  void send(Message message);
}

public record Message(NotificationKind kind,          // ERROR only in the MVP
                      List<Recipient> recipients,     // name and email, resolved by the caller
                      String subject,
                      String body) {}
```

## Mails

All mails are plain text in English, from the configured AET sender, with the subject prefix `[Lanyard]`.

**Tasks failed** (`ERROR`)

```text
Subject: [Lanyard] 2 changes on GitHub failed

Lanyard could not complete these changes on GitHub after several attempts.
It tries each of them again once a day and tells you again while they fail.

- Hyperion (ls1intum): add @octo-student1 to hyperion-developers
  Last error: GitHub answered 403: Resource not accessible by integration
- Demo (sandbox-org): remove @octo-member from the organization
  Last error: GitHub could not be reached

Open Lanyard: https://<host>/manage
```

**Installation unusable** (`ERROR`, platform admins)

```text
Subject: [Lanyard] The GitHub App is no longer usable in sandbox-org

GitHub reports that the Lanyard App was suspended in sandbox-org.
Lanyard pauses all changes in this organization until the installation is verified again.
Ask an owner of sandbox-org to check the installation, then click "Check again" on
https://<host>/manage/platform/orgs
```

**Conduct page not fetched** (`ERROR`, platform admins)

```text
Subject: [Lanyard] The code of conduct page could not be fetched for 24 hours

Lanyard shows the copy from <fetchedAt>. Requests still work.
Source: <conductSourceUrl>   Last error: <lastError>
```

**Owner not removed** (`ERROR`, platform admins)

```text
Subject: [Lanyard] An owner of sandbox-org was not removed

The last Lanyard membership of @octo-owner in sandbox-org ended, but @octo-owner is an
owner of the organization. Lanyard never removes owners. Decide on GitHub whether this
person should stay an owner.
```
