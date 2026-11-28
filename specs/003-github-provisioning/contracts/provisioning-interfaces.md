# Contract: `ProvisioningCommands`, `ProvisioningEvents` and task payloads

**Feature**: `specs/003-github-provisioning`

The public Java surface of the `provisioning` module (PROJECT_LAYOUT.md section 2). Organization Management (spec 004), Access Management (specs 004 to 006) and Enforcement (spec 006) use only this.

---

## `ProvisioningCommands`

```java
public interface ProvisioningCommands {

  // Outbox — call inside the caller's transaction
  UUID queue(TaskRequest request);                    // returns the pending task with the same dedupe key if there is one;
                                                       // a failed one with that key is set back to PENDING instead of adding a row
  boolean cancelPending(String dedupeKey);             // cancels a PENDING or FAILED task; true if one was cancelled

  // Outcomes — for subscribers and their catch-up job
  List<TaskOutcome> unappliedOutcomes(int limit);
  void markApplied(UUID taskId);
  List<TaskView> tasksOf(UUID membershipId);           // state of each resource of a membership (DD-32)

  // Read-only GitHub queries for Organization Management (spec 004)
  GitHubOrgInfo resolveOrg(String login);                       // GET /orgs/{login}, no authentication
  Optional<InstallationInfo> findOrgInstallation(String orgLogin); // GET /orgs/{org}/installation, App JWT
  InstallationInfo readInstallation(long installationId);       // GET /app/installations/{id}, App JWT
  List<GitHubRepoInfo> listRepositories(long installationId);   // GET /installation/repositories
  Optional<GitHubTeamInfo> findTeam(long installationId, String orgLogin, String slug);

  // Installation registry
  void registerInstallation(long installationId, long githubOrgId);
  void pauseInstallation(long installationId);
  void unregisterInstallation(long installationId);
}

public record TaskRequest(TaskType type, String dedupeKey, String lane,
                          UUID membershipId, UUID resourceId, JsonNode payload) {}
```

Helper factories (`TaskRequests.addMember(...)`, `TaskRequests.removeFromOrg(...)` and so on) build the dedupe key, the lane and the payload, so callers never write them by hand.

## `ProvisioningEvents`

Published after the commit of the transaction that recorded them (`@TransactionalEventListener(phase = AFTER_COMMIT)` on the subscriber side). Subscribers must be idempotent.

```java
public sealed interface ProvisioningEvent permits TaskOutcome, TaskFailed, InstallationChanged, GitHubChanged {}

public record TaskOutcome(UUID taskId, TaskType type, UUID membershipId, UUID resourceId,
                          Outcome outcome, Instant at, JsonNode details) implements ProvisioningEvent {}
// Outcome: ADDED, INVITED, JOINED, INVITATION_FAILED, REMOVED, ALREADY_DONE,
//          TEAM_CREATED (details: githubTeamId, slug), ROLE_SET, CANCELLED, SKIPPED_OWNER

public record TaskFailed(UUID taskId, TaskType type, UUID membershipId, UUID resourceId,
                         FailureKind kind, String lastError, Instant at) implements ProvisioningEvent {}
// FailureKind: USER_GONE, TEAM_MISSING, PERMANENT, RETRIES_EXHAUSTED

public record InstallationChanged(long installationId, long accountId, String accountLogin,
                                  Action action) implements ProvisioningEvent {}
// Action: CREATED, DELETED, SUSPENDED, UNSUSPENDED, NEW_PERMISSIONS_ACCEPTED, REPOSITORIES_CHANGED

public record GitHubChanged(long githubOrgId, String event, String action, JsonNode details) implements ProvisioningEvent {}
// In the MVP: org renamed and repository renamed carry the new name; everything else is recorded only.
```

## Who reacts to what (MVP)

| Event | Subscriber | Spec | Effect |
|---|---|---|---|
| `TaskOutcome` `ADDED` or `JOINED` | Access | 004 | Membership `PROVISIONING` → `ACTIVE`; `startsAt` = `at`; `endsAt` from the grant |
| `TaskOutcome` `INVITATION_FAILED` | Access | 004 | Membership → `ENDED`, `INVITATION_EXPIRED` |
| `TaskOutcome` `TEAM_CREATED` | Organization | 004 | Stores the team ID and slug; queues the repository roles |
| `TaskOutcome` `SKIPPED_OWNER` | Platform alert | 006 | Platform admins are told |
| `TaskFailed` `USER_GONE` on `ADD_MEMBER` | Access | 004 | Membership → `ENDED`, `PROVISIONING_FAILED` |
| `TaskFailed` (any) | Enforcement | 006 | Error mail; daily re-queue |
| `InstallationChanged` | Organization | 004 | Verify again, pause or unregister |
| `GitHubChanged` org or repository renamed | Organization | 004 | Update the stored login or name |

## Task payloads

All payloads carry the org by numeric ID and the login at queue time, and the installation ID.

```jsonc
// ADD_MEMBER, REMOVE_MEMBER
{ "org": { "id": 11111, "login": "ls1intum", "installationId": 22222 },
  "resourceKind": "GITHUB",
  "team": { "id": 33333, "slug": "hyperion-developers", "role": "DEVELOPER" },
  "user": { "githubId": 1001, "login": "octo-student1" } }

// REMOVE_FROM_ORG
{ "org": { ... }, "user": { "githubId": 1001, "login": "octo-student1" } }

// CREATE_TEAM
{ "org": { ... }, "name": "hyperion-developers", "description": "Hyperion developers (managed by Lanyard)",
  "parentTeamId": 44444, "role": "DEVELOPER" }

// SET_TEAM_REPO_ROLE, REMOVE_TEAM_REPO
{ "org": { ... }, "team": { "id": 33333, "slug": "hyperion-developers" },
  "repo": { "id": 55555, "fullName": "ls1intum/hyperion" }, "permission": "push" }   // "maintain" for the maintainers team

// CANCEL_INVITATION
{ "org": { ... }, "invitationId": 66666 }
```
