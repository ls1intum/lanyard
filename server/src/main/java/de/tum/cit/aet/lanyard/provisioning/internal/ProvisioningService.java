package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.MEMBERS_READ;
import static de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway.Scope.REPOS_READ;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubFailure;
import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubGateway;
import de.tum.cit.aet.lanyard.provisioning.internal.github.GitHubSnapshot;

@Service
class ProvisioningService implements ProvisioningCommands {

    private final Tasks tasks;

    private final InstallationDirectory installations;

    private final GitHubGateway github;

    private final GitHubSnapshot snapshots;

    ProvisioningService(Tasks tasks, InstallationDirectory installations, GitHubGateway github,
            GitHubSnapshot snapshots) {
        this.tasks = tasks;
        this.installations = installations;
        this.github = github;
        this.snapshots = snapshots;
    }

    @Override
    @Transactional
    public int cancelPendingWithPrefix(String prefix) {
        return tasks.cancelWithPrefix(prefix);
    }

    @Override
    public OrgSnapshot snapshot(Org org) {
        try {
            return snapshots.read(org);
        }
        catch (GitHubFailure error) {
            throw unavailable(error);
        }
    }

    @Override
    public PendingWork pendingWork(long orgId) {
        var users = new HashSet<Long>();
        var teams = new HashSet<String>();
        for (Payload payload : tasks.openPayloads(orgId)) {
            if (payload.user() != null) {
                users.add(payload.user().id());
            }
            if (payload.team() != null) {
                teams.add(payload.team().slug());
            }
        }
        return new PendingWork(Set.copyOf(users), Set.copyOf(teams));
    }

    @Override
    @Transactional
    public UUID queue(TaskRequest request) {
        return tasks.queue(request);
    }

    @Override
    @Transactional
    public boolean cancelPending(String key) {
        return tasks.cancel(key);
    }

    @Override
    public int cancelOpenTasks(long githubOrgId) {
        return tasks.cancelOrg(githubOrgId);
    }

    @Override
    public List<Task> tasksOf(UUID membershipId) {
        return tasks.forMembership(membershipId);
    }

    @Override
    public boolean hasOpenTasks(Collection<UUID> membershipIds) {
        return !membershipIds.isEmpty() && tasks.anyOpen(membershipIds);
    }

    @Override
    public int deleteTasks(Collection<UUID> membershipIds) {
        return membershipIds.isEmpty() ? 0 : tasks.delete(membershipIds);
    }

    @Override
    public Map<UUID, Task> latestAdditions(Collection<UUID> membershipIds) {
        return tasks.latest(membershipIds, Type.ADD_MEMBER);
    }

    @Override
    public List<Task> unappliedOutcomes(int limit) {
        return tasks.unapplied(limit);
    }

    @Override
    public Optional<Task> outcome(UUID taskId) {
        return tasks.outcome(taskId);
    }

    @Override
    public Optional<Task> lockUnapplied(UUID taskId) {
        return tasks.lockUnapplied(taskId);
    }

    @Override
    public void markApplied(UUID taskId) {
        tasks.markApplied(taskId);
    }

    @Override
    public GitHubOrg resolveOrg(String login) {
        try {
            var org = github.publicGet("/orgs/{org}", login);
            return new GitHubOrg(org.required("id").asLong(), org.required("login").asString());
        }
        catch (GitHubFailure error) {
            if (error.status() == 404) {
                throw DomainProblem.invalid("github_org_not_found");
            }
            throw unavailable(error);
        }
    }

    @Override
    public Optional<Installation> findOrgInstallation(String login) {
        try {
            var data = github.appGet("/orgs/{org}/installation", login);
            var account = data.required("account");
            Map<String, String> permissions = new HashMap<>();
            data.path("permissions").properties()
                    .forEach(field -> permissions.put(field.getKey(), field.getValue().asString()));
            return Optional.of(new Installation(data.required("id").asLong(), account.required("id").asLong(),
                    account.path("type").asString(), data.path("repository_selection").asString(),
                    !data.path("suspended_at").isNull() && !data.path("suspended_at").isMissingNode(),
                    Map.copyOf(permissions)));
        }
        catch (GitHubFailure error) {
            if (error.status() == 404) {
                return Optional.empty();
            }
            throw unavailable(error);
        }
    }

    @Override
    public List<Repo> listRepositories(long installationId) {
        try {
            return github.list(installationId, REPOS_READ, "repositories", "/installation/repositories").stream()
                    .map(repo -> new Repo(repo.required("id").asLong(), repo.required("full_name").asString()))
                    .toList();
        }
        catch (GitHubFailure error) {
            throw unavailable(error);
        }
    }

    @Override
    public Optional<Team> findTeam(long installationId, String org, String slug) {
        try {
            var team = github.call(installationId, MEMBERS_READ, null, HttpMethod.GET, null, "/orgs/{org}/teams/{slug}",
                    org, slug);
            return Optional.of(new Team(team.required("id").asLong(), team.required("slug").asString(), null));
        }
        catch (GitHubFailure error) {
            if (error.status() == 404) {
                return Optional.empty();
            }
            throw unavailable(error);
        }
    }

    @Override
    public List<User> listOwners(long installationId, String org) {
        try {
            return github.list(installationId, MEMBERS_READ, null, Map.of("role", "admin"), "/orgs/{org}/members", org)
                    .stream().map(user -> new User(user.required("id").asLong(), user.required("login").asString()))
                    .toList();
        }
        catch (GitHubFailure error) {
            throw unavailable(error);
        }
    }

    @Override
    @Transactional
    public void registerInstallation(long id, long org, String login) {
        installations.register(id, org, login);
    }

    @Override
    @Transactional
    public void pauseInstallation(long id, long org) {
        installations.pause(id, org);
        github.invalidate(id);
    }

    @Override
    public int requeueFailed(Instant now) {
        return tasks.requeue(now);
    }

    @Override
    public List<Task> unreportedFailures(int limit) {
        return tasks.unreported(limit);
    }

    @Override
    public void markReported(UUID id, Instant failureAt, Instant at) {
        tasks.markReported(id, failureAt, at);
    }

    private static DomainProblem unavailable(GitHubFailure error) {
        var problem = new DomainProblem(503, "github_unavailable", error.getMessage());
        problem.initCause(error);
        return problem;
    }

    @Override
    public TaskRunPage taskRuns(RunFilter filter, int page, int size) {
        return tasks.runs(filter, page, size);
    }
}
