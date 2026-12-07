package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CleanupMode;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.EnforcementMode;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationState;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "github_org")
class GitHubOrganization extends AssignedIdEntity<UUID> {

    @Id
    private UUID id;

    @Column(nullable = false)
    private long githubId;

    @Column(nullable = false)
    private String login;

    private Long installationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrganizationState state;

    private Instant lastCheckAt;

    @Enumerated(EnumType.STRING)
    private InstallationProblem problem;

    private Instant ownersReadAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EnforcementMode enforcementMode = EnforcementMode.DRY_RUN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CleanupMode cleanupMode = CleanupMode.AUTOMATIC;

    protected GitHubOrganization() {
    }

    GitHubOrganization(UUID id, long githubId, String login) {
        this.id = id;
        this.githubId = githubId;
        this.login = login;
        this.state = OrganizationState.WAITING_FOR_INSTALLATION;
    }

    @Override
    public UUID getId() {
        return id;
    }

    void rename(String newLogin) {
        this.login = newLogin;
    }

    CleanupMode cleanupMode() {
        return cleanupMode;
    }

    void cleanupMode(CleanupMode mode) {
        this.cleanupMode = mode;
    }

    EnforcementMode enforcementMode() {
        return enforcementMode;
    }

    void enforcementMode(EnforcementMode mode) {
        this.enforcementMode = mode;
    }

    void ownersRead(Instant at) {
        this.ownersReadAt = at;
    }

    /** Records an installation check: READY without a problem, PROBLEM otherwise. */
    void recordCheck(Long installation, InstallationProblem found, Instant at) {
        this.installationId = installation;
        this.state = found == null ? OrganizationState.READY : OrganizationState.PROBLEM;
        this.lastCheckAt = at;
        this.problem = found;
    }
}
