package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface GitHubRepositoryRepository extends JpaRepository<GitHubRepository, GitHubRepository.Key> {

    String IN_ORGANIZATION = """
            r.projectId IN (SELECT p.id FROM CatalogProject p JOIN GitHubOrganization o ON o.id = p.organizationId
                WHERE o.githubId = :githubOrgId)
            """;

    List<GitHubRepository> findByProjectIdOrderByFullName(UUID projectId);

    @Query("SELECT r FROM GitHubRepository r WHERE " + IN_ORGANIZATION)
    List<GitHubRepository> findInOrganization(long githubOrgId);

    @Query("SELECT r FROM GitHubRepository r WHERE r.githubRepoId = :githubRepoId AND " + IN_ORGANIZATION)
    List<GitHubRepository> findInOrganization(long githubOrgId, long githubRepoId);

    /** Deletes in bulk (PRJ-9, spec 017); the transaction writes pending changes first. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GitHubRepository g WHERE g.projectId = :id")
    int deleteByProject(UUID id);
}
