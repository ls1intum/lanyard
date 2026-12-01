package de.tum.cit.aet.lanyard.organization.internal;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "github_resource")
class GitHubResource extends AssignedIdEntity<UUID> {

    @Id
    private UUID projectId;

    private Long parentTeamId;

    protected GitHubResource() {
    }

    GitHubResource(UUID projectId, Long parentTeamId) {
        this.projectId = projectId;
        this.parentTeamId = parentTeamId;
    }

    @Override
    public UUID getId() {
        return projectId;
    }

    Long parentTeamId() {
        return parentTeamId;
    }
}
