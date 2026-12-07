package de.tum.cit.aet.lanyard.organization.internal;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** One owner of a GitHub org, as the last successful owner read reported it (spec 007 FR-002). */
@Entity
@IdClass(GitHubOrgOwner.Key.class)
@Table(name = "github_org_owner")
class GitHubOrgOwner extends AssignedIdEntity<GitHubOrgOwner.Key> {

    record Key(UUID organizationId, long githubUserId) implements Serializable {
    }

    @Id
    private UUID organizationId;

    @Id
    private long githubUserId;

    @Column(nullable = false)
    private String login;

    protected GitHubOrgOwner() {
    }

    GitHubOrgOwner(UUID organizationId, long githubUserId, String login) {
        this.organizationId = organizationId;
        this.githubUserId = githubUserId;
        this.login = login;
    }

    @Override
    public Key getId() {
        return new Key(organizationId, githubUserId);
    }

    UUID organizationId() {
        return organizationId;
    }

    long githubUserId() {
        return githubUserId;
    }

    String login() {
        return login;
    }

    void rename(String newLogin) {
        this.login = newLogin;
    }
}
