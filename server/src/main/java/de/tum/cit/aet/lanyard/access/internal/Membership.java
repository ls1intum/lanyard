package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

/**
 * Field names match {@link MembershipStore.Member}, so repository queries can return it directly. Updates write only
 * the changed columns.
 */
@Entity
@DynamicUpdate
@Table(name = "membership")
class Membership {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID user;

    @Column(name = "organization_id", nullable = false)
    private UUID org;

    @Column(name = "project_id", nullable = false)
    private UUID project;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MembershipStatus status;

    @Column(name = "grant_id", nullable = false)
    private UUID grant;

    private Instant startsAt;

    private Instant endsAt;

    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    private EndReason endReason;

    protected Membership() {
    }

    Membership(UUID user, UUID org, UUID project, UUID grant, Role role, Instant endsAt) {
        this.user = user;
        this.org = org;
        this.project = project;
        this.grant = grant;
        this.role = role;
        this.status = MembershipStatus.PROVISIONING;
        this.endsAt = endsAt;
    }

    UUID id() {
        return id;
    }

    MembershipStore.Member member() {
        return new MembershipStore.Member(id, user, org, project, role, status, grant, startsAt, endsAt, endedAt,
                endReason);
    }

    void renew(UUID newGrant, Instant end) {
        this.grant = newGrant;
        this.endsAt = end;
    }

    void activate(Instant started, Instant ends) {
        this.status = MembershipStatus.ACTIVE;
        this.startsAt = started;
        this.endsAt = ends;
    }

    void end(Instant at, EndReason reason) {
        this.status = MembershipStatus.ENDED;
        this.endedAt = at;
        this.endReason = reason;
    }
}
