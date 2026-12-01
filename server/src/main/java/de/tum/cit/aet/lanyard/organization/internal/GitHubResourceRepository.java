package de.tum.cit.aet.lanyard.organization.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

interface GitHubResourceRepository extends Repository<GitHubResource, UUID> {

    GitHubResource save(GitHubResource resource);

    Optional<GitHubResource> findById(UUID projectId);
}
