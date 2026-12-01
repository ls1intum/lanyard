package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Repo;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class InstallationDirectory {

    private final GitHubInstallationRepository installations;

    private final GitHubRepositoryNameRepository repositoryNames;

    InstallationDirectory(GitHubInstallationRepository installations, GitHubRepositoryNameRepository repositoryNames) {
        this.installations = installations;
        this.repositoryNames = repositoryNames;
    }

    @Transactional
    void register(long id, long org, String login) {
        installations.pauseOthers(org, id);
        upsert(id, org, login, false);
    }

    @Transactional
    void pause(long id, long org) {
        upsert(id, org, null, true);
    }

    /** Inserts the installation, or updates its paused state and non-null login. The organization never changes. */
    private void upsert(long id, long org, String login, boolean paused) {
        installations.findLockedById(id).ifPresentOrElse(installation -> installation.update(login, paused),
                () -> installations.save(new GitHubInstallation(id, org, login, paused)));
    }

    Optional<Org> active(long org) {
        return installations.findByGithubOrgIdAndPausedFalse(org)
                .map(installation -> new Org(installation.githubOrgId(), installation.login(), installation.id()));
    }

    boolean isRegistered(long installation, long org) {
        return installations.existsByIdAndGithubOrgIdAndPausedFalse(installation, org);
    }

    @Transactional
    void repositoryRenamed(long org, long repo, String fullName) {
        repositoryNames.findById(repo).ifPresentOrElse(name -> name.rename(org, fullName),
                () -> repositoryNames.save(new GitHubRepositoryName(repo, org, fullName)));
    }

    Repo currentRepo(Org org, Repo repo) {
        if (repo == null) {
            return null;
        }
        return repositoryNames.findByGithubRepoIdAndGithubOrgId(repo.id(), org.id())
                .map(name -> new Repo(repo.id(), name.fullName())).orElse(repo);
    }

    void rename(long org, String login) {
        installations.rename(org, login);
    }
}
