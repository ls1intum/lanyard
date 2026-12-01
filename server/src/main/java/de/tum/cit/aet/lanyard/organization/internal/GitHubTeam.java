package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@IdClass(GitHubTeam.Key.class)
@Table(name = "github_team")
class GitHubTeam extends AssignedIdEntity<GitHubTeam.Key> {

    record Key(UUID projectId, Role role) implements Serializable {
    }

    @Id
    private UUID projectId;

    @Id
    @Enumerated(EnumType.STRING)
    private Role role;

    @Column(nullable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String slug;

    private Long githubTeamId;

    protected GitHubTeam() {
    }

    GitHubTeam(UUID projectId, UUID organizationId, Role role, String name, String slug) {
        this.projectId = projectId;
        this.organizationId = organizationId;
        this.role = role;
        this.name = name;
        this.slug = slug;
    }

    @Override
    public Key getId() {
        return new Key(projectId, role);
    }

    /** Stores the ID and slug GitHub assigned when it created the team. */
    void created(Long teamId, String createdSlug) {
        this.githubTeamId = teamId;
        this.slug = createdSlug;
    }

    CatalogQueries.TeamRow row() {
        return new CatalogQueries.TeamRow(role, name, slug, githubTeamId);
    }
}
