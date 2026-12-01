package de.tum.cit.aet.lanyard.access;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

/** Access requests, reviews and memberships: what people ask for, what maintainers decide, and the views of both. */
public interface AccessWorkflow {

    enum MembershipStatus {
        PROVISIONING, ACTIVE, ENDED
    }

    enum EndReason {
        REVOKED, EXPIRED, INVITATION_EXPIRED, PROVISIONING_FAILED
    }

    enum WaitingFor {
        SIGN_IN_AND_GITHUB_LINK, TEAM_SETUP, INVITATION_ACCEPTANCE
    }

    enum NotOpenBecause {
        INSTALLATION_NOT_VERIFIED, BEING_SET_UP, NO_MAINTAINER, REQUESTS_SWITCHED_OFF
    }

    enum RequestStatus {
        PENDING, APPROVED, REJECTED
    }

    enum GitHubState {
        QUEUED, INVITATION_SENT, IN_TEAM, REMOVED, FAILED
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Maintainer(UUID userId, String tumId, String name, String githubLogin, MembershipStatus status,
            LocalDate endsAt, WaitingFor waitingFor) {
    }

    record MaintainerRole(UUID projectId, String projectName, MembershipStatus status, Instant endsAt) {
    }

    record ActiveMember(String tumId, String name, String email, Role role) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OpenState(boolean open, List<NotOpenBecause> notOpenBecause) {
    }

    record ConductText(String html, URI sourceUrl, String sha256, Instant fetchedAt) {
    }

    record Conduct(ConductText conduct, ConductText guidelines) {
    }

    record AccessPeriods(List<String> presets, String maximum) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OwnRequest(UUID id, UUID projectId, String projectName, RequestStatus status, Instant requestedAt,
            Instant decidedAt, String rejectionComment, String period) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Requester(UUID userId, String name, String tumId, String githubId, String githubLogin, URI avatarUrl,
            URI profileUrl) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ReviewItem(UUID id, RequestStatus status, Instant requestedAt, Requester requester, String period,
            Instant conductAcceptedAt, String rejectionComment) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record GitHubMembership(GitHubState state, String orgLogin, String teamSlug, URI invitationUrl) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OwnMembership(UUID id, UUID projectId, String projectName, Role role, MembershipStatus status,
            Instant startsAt, Instant endsAt, Instant endedAt, EndReason endReason, GitHubMembership github) {
    }

    record ConductHealth(URI sourceUrl, Instant fetchedAt, String lastError, Instant firstAttemptAt) {
    }

    Maintainer appoint(UUID project, String tumId, LocalDate endsAt, Caller caller);

    Maintainer renew(UUID project, UUID user, LocalDate endsAt, Caller caller);

    void remove(UUID project, UUID user, Caller caller);

    List<Maintainer> maintainers(UUID project);

    List<MaintainerRole> maintainerRoles(UUID user);

    List<UUID> activeMaintainers(UUID project);

    List<ActiveMember> activeProjectMembers(UUID project);

    List<String> maintainerNames(UUID project);

    int memberCount(UUID project);

    OpenState openState(UUID project, boolean reasons);

    Conduct conduct();

    ConductHealth conductHealth();

    AccessPeriods accessPeriods();

    OwnRequest request(UUID project, String conductSha256, Caller caller);

    List<OwnRequest> ownRequests(Caller caller);

    OwnRequest ownRequest(UUID id, Caller caller);

    List<ReviewItem> review(UUID project, RequestStatus status, Caller caller);

    ReviewItem approve(UUID id, boolean pictureConfirmed, Caller caller);

    ReviewItem reject(UUID id, String comment, Caller caller);

    List<OwnMembership> ownMemberships(Caller caller);
}
