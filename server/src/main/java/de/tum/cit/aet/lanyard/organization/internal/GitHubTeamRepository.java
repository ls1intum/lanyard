package de.tum.cit.aet.lanyard.organization.internal;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface GitHubTeamRepository extends JpaRepository<GitHubTeam, GitHubTeam.Key> {

    List<GitHubTeam> findByProjectIdOrderByRole(UUID projectId);

    @Query("SELECT t.slug FROM GitHubTeam t WHERE t.organizationId = :organization")
    Set<String> findSlugs(UUID organization);
}
