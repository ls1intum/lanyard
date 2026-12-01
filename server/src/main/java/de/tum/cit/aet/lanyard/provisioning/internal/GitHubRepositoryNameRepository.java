package de.tum.cit.aet.lanyard.provisioning.internal;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface GitHubRepositoryNameRepository extends JpaRepository<GitHubRepositoryName, Long> {

    Optional<GitHubRepositoryName> findByGithubRepoIdAndGithubOrgId(long githubRepoId, long githubOrgId);
}
