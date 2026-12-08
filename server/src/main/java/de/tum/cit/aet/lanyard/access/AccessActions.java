package de.tum.cit.aet.lanyard.access;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnMembership;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnRequest;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

/**
 * Phase 2 actions on access: offboarding (spec 012), revocation and withdrawal (spec 013) and direct grants
 * (spec 014).
 */
public interface AccessActions {

    record OffboardedMembership(UUID membershipId, UUID projectId, String projectName, Role role) {
    }

    record Offboarding(boolean applied, List<OffboardedMembership> memberships, int grantsCancelled) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Candidate(UUID userId, String name, String tumId, String githubLogin, URI avatarUrl) {
    }

    /** A direct grant waiting for acceptance; {@code expiresAt} is when it lapses (DD-43). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DirectGrant(UUID id, UUID projectId, String projectName, UUID userId, String name, String tumId,
            String githubLogin, String period, String reason, Instant grantedAt, Instant expiresAt) {
    }

    /** A person as platform admins find them (spec 012 US1). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Person(UUID userId, String tumId, String name, String email, String githubLogin, Instant lastSignInAt,
            Instant offboardedAt, boolean offboarded, int openMemberships) {
    }

    List<Person> people(String query, Caller caller);

    Offboarding offboard(UUID user, boolean preview, Caller caller);

    /**
     * Removes a person's GitHub link (spec 018). Refused with {@code 409 open_access} while the person has a pending or
     * active membership, a pending request or a waiting direct grant: offboard them first.
     */
    void unlinkGitHub(UUID user, Caller caller);

    void revoke(UUID membership, String comment, Caller caller);

    OwnRequest withdraw(UUID grant, Caller caller);

    List<Candidate> grantCandidates(UUID project, String query, Caller caller);

    DirectGrant grantDirectly(UUID project, UUID user, Period duration, LocalDate endDate, String reason,
            Caller caller);

    List<DirectGrant> directGrants(UUID project, Caller caller);

    List<DirectGrant> waitingGrants(Caller caller);

    OwnMembership acceptGrant(UUID grant, String conductSha256, Caller caller);

    void cancelGrant(UUID grant, Caller caller);

    void extendDirectly(UUID membership, LocalDate endDate, String reason, Caller caller);

    /** Cancels the direct grants whose acceptance timeout or end date passed; returns how many (DD-43). */
    int lapseGrants();
}
