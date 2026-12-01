package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface GitHubOrganizationRepository extends JpaRepository<GitHubOrganization, UUID> {

    String ORGANIZATION = """
            SELECT new de.tum.cit.aet.lanyard.organization.internal.CatalogQueries$Organization(o.id, o.githubId,
                o.login, o.installationId, o.state, o.lastCheckAt, o.problem,
                (SELECT count(*) FROM CatalogProject p WHERE p.organizationId = o.id))
            FROM GitHubOrganization o
            """;

    @Query(ORGANIZATION + " ORDER BY lower(o.login)")
    List<CatalogQueries.Organization> findOrganizations();

    @Query(ORGANIZATION + " WHERE o.id = :id")
    Optional<CatalogQueries.Organization> findOrganization(UUID id);

    @Query(ORGANIZATION + " WHERE o.githubId = :githubId")
    Optional<CatalogQueries.Organization> findOrganizationByGitHubId(long githubId);

    boolean existsByGithubId(long githubId);

    /** Locks the row until the transaction ends. */
    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GitHubOrganization> findLockedById(UUID id);

    Optional<GitHubOrganization> findByGithubId(long githubId);
}
