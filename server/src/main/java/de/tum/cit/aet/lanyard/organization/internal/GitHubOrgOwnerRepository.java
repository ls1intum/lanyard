package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface GitHubOrgOwnerRepository extends JpaRepository<GitHubOrgOwner, GitHubOrgOwner.Key> {

    List<GitHubOrgOwner> findByOrganizationIdOrderByLogin(UUID organizationId);

    List<GitHubOrgOwner> findByGithubUserId(long githubUserId);

    boolean existsByOrganizationIdAndGithubUserId(UUID organizationId, long githubUserId);
}
