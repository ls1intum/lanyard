package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface GitHubTeamRepository extends JpaRepository<GitHubTeam, GitHubTeam.Key> {

    List<GitHubTeam> findByProjectIdOrderByRole(UUID projectId);

    @Query("SELECT t.slug FROM GitHubTeam t WHERE t.organizationId = :organization")
    Set<String> findSlugs(UUID organization);

    /** Deletes in bulk (PRJ-9, spec 017); the transaction writes pending changes first. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GitHubTeam g WHERE g.projectId = :id")
    int deleteByProject(UUID id);
}
