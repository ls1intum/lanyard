package de.tum.cit.aet.lanyard.organization.internal;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "github_resource")
class GitHubResource extends AssignedIdEntity<UUID> {

    @Id
    private UUID projectId;

    /** Whether enforcement corrects the project's two teams (PRJ-8, GA-16). */
    @Column(nullable = false)
    private boolean reconcile = true;

    protected GitHubResource() {
    }

    GitHubResource(UUID projectId) {
        this.projectId = projectId;
    }

    @Override
    public UUID getId() {
        return projectId;
    }

    boolean reconcile() {
        return reconcile;
    }

    void reconcile(boolean enabled) {
        this.reconcile = enabled;
    }
}
