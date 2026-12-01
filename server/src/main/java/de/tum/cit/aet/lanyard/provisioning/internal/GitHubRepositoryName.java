package de.tum.cit.aet.lanyard.provisioning.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The latest full name of a GitHub repository, learned from rename webhooks. */
@Entity
@Table(name = "github_repository_name")
class GitHubRepositoryName {

    @Id
    private Long githubRepoId;

    @Column(nullable = false)
    private long githubOrgId;

    @Column(nullable = false)
    private String fullName;

    protected GitHubRepositoryName() {
    }

    GitHubRepositoryName(long githubRepoId, long githubOrgId, String fullName) {
        this.githubRepoId = githubRepoId;
        this.githubOrgId = githubOrgId;
        this.fullName = fullName;
    }

    String fullName() {
        return fullName;
    }

    void rename(long orgId, String name) {
        githubOrgId = orgId;
        fullName = name;
    }
}
