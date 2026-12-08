package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface CatalogProjectRepository extends JpaRepository<CatalogProject, UUID> {

    /** A project with its organization, how many teams GitHub created, and how many repositories lack a role. */
    String PROJECT = """
            SELECT p.id, p.organizationId,
                o.login, p.name, p.description, p.acceptsRequests, o.state,
                (SELECT count(*) FROM GitHubTeam t WHERE t.projectId = p.id AND t.githubTeamId IS NOT NULL),
                (SELECT count(*) FROM GitHubRepository r WHERE r.projectId = p.id
                    AND (r.developersRoleSet = false OR r.maintainersRoleSet = false))
            FROM CatalogProject p JOIN GitHubOrganization o ON o.id = p.organizationId
            """;

    @Query(PROJECT + " ORDER BY lower(p.name), p.id")
    List<CatalogQueries.ProjectRow> findProjects();

    @Query(PROJECT + " WHERE p.organizationId = :organization ORDER BY lower(p.name), p.id")
    List<CatalogQueries.ProjectRow> findProjects(UUID organization);

    @Query(PROJECT + " WHERE p.id = :id")
    Optional<CatalogQueries.ProjectRow> findProject(UUID id);

    /** Locks the row until the transaction ends. */
    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CatalogProject> findLockedById(UUID id);

    @Query("""
            SELECT p.name FROM GitHubRepository r JOIN CatalogProject p ON p.id = r.projectId
            WHERE p.organizationId = :organization AND r.githubRepoId = :repository ORDER BY p.name
            """)
    List<String> findNamesMapping(UUID organization, long repository);

    /** Deletes in bulk (PRJ-9, spec 017); the transaction writes pending changes first. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM CatalogProject c WHERE c.id = :id")
    int deleteProject(UUID id);
}
