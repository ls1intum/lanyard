package de.tum.cit.aet.lanyard.organization.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface GitHubResourceRepository extends Repository<GitHubResource, UUID> {

    GitHubResource save(GitHubResource resource);

    Optional<GitHubResource> findById(UUID projectId);

    /** Deletes in bulk (PRJ-9, spec 017); the transaction writes pending changes first. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GitHubResource g WHERE g.projectId = :id")
    int deleteByProject(UUID id);
}
