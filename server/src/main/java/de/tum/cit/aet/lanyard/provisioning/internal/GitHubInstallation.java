package de.tum.cit.aet.lanyard.provisioning.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A GitHub App installation in an organization. At most one installation per organization is active. */
@Entity
@Table(name = "github_installation")
class GitHubInstallation {

    @Id
    private Long id;

    @Column(nullable = false)
    private long githubOrgId;

    private String login;

    private boolean paused;

    protected GitHubInstallation() {
    }

    GitHubInstallation(long id, long githubOrgId, String login, boolean paused) {
        this.id = id;
        this.githubOrgId = githubOrgId;
        this.login = login;
        this.paused = paused;
    }

    long id() {
        return id;
    }

    long githubOrgId() {
        return githubOrgId;
    }

    String login() {
        return login;
    }

    /** Sets the paused state and keeps the login when {@code newLogin} is null. */
    void update(String newLogin, boolean pause) {
        paused = pause;
        if (newLogin != null) {
            login = newLogin;
        }
    }
}
