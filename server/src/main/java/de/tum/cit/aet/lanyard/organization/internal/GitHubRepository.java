package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@IdClass(GitHubRepository.Key.class)
@Table(name = "github_repository")
class GitHubRepository extends AssignedIdEntity<GitHubRepository.Key> {

    record Key(UUID projectId, long githubRepoId) implements Serializable {
    }

    @Id
    private UUID projectId;

    @Id
    private long githubRepoId;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private boolean developersRoleSet;

    @Column(nullable = false)
    private boolean maintainersRoleSet;

    private UUID developersRoleTaskId;

    private UUID maintainersRoleTaskId;

    protected GitHubRepository() {
    }

    GitHubRepository(UUID projectId, long githubRepoId, String fullName) {
        this.projectId = projectId;
        this.githubRepoId = githubRepoId;
        this.fullName = fullName;
    }

    @Override
    public Key getId() {
        return new Key(projectId, githubRepoId);
    }

    void rename(String newFullName) {
        this.fullName = newFullName;
    }

    /** Replaces the owner part of the full name after the organization was renamed. */
    void renameOwner(String login) {
        this.fullName = login + fullName.substring(fullName.indexOf('/'));
    }

    /** Remembers the queued task that grants the team of {@code role} its role on this repository. */
    void roleQueued(Role role, UUID task) {
        if (role == Role.DEVELOPER) {
            developersRoleTaskId = task;
        }
        else {
            maintainersRoleTaskId = task;
        }
    }

    /** Marks the role of {@code role} as set if {@code task} is the task last queued for it. */
    void roleSet(Role role, UUID task) {
        if (role == Role.DEVELOPER && Objects.equals(developersRoleTaskId, task)) {
            developersRoleSet = true;
        }
        if (role == Role.MAINTAINER && Objects.equals(maintainersRoleTaskId, task)) {
            maintainersRoleSet = true;
        }
    }

    CatalogQueries.RepositoryRow row() {
        return new CatalogQueries.RepositoryRow(githubRepoId, fullName, developersRoleSet, maintainersRoleSet);
    }
}
