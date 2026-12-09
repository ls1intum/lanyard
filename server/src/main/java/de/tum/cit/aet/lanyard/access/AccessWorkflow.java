package de.tum.cit.aet.lanyard.access;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory.DirectoryStatus;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;

/** Access requests, reviews and memberships: what people ask for, what maintainers decide, and the views of both. */
public interface AccessWorkflow {

    enum MembershipStatus {
        PROVISIONING, ACTIVE, ENDED
    }

    enum EndReason {
        REVOKED, EXPIRED, INVITATION_EXPIRED, PROVISIONING_FAILED, OFFBOARDED
    }

    enum WaitingFor {
        SIGN_IN_AND_GITHUB_LINK, TEAM_SETUP, INVITATION_ACCEPTANCE
    }

    enum NotOpenBecause {
        INSTALLATION_NOT_VERIFIED, BEING_SET_UP, NO_MAINTAINER, REQUESTS_SWITCHED_OFF
    }

    enum RequestStatus {
        PENDING, APPROVED, REJECTED, WITHDRAWN, CANCELLED
    }

    /** A request for new access, or an extension of a membership (spec 008). */
    enum GrantKind {
        NEW, RENEW
    }

    enum GitHubState {
        QUEUED, INVITATION_SENT, IN_TEAM, REMOVED, FAILED
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Maintainer(UUID userId, String tumId, String name, String githubLogin, MembershipStatus status,
            LocalDate endsAt, WaitingFor waitingFor) {
    }

    /** Why a person found by the lookup cannot be appointed now. */
    enum NotAppointable {
        ALREADY_MAINTAINER, YOURSELF
    }

    /** A person to appoint (spec 019); {@code inLanyard} when they have an account, a placeholder included. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MaintainerCandidate(String tumId, String name, String email, boolean inLanyard, String githubLogin,
            NotAppointable notAppointable) {
    }

    record MaintainerCandidates(List<MaintainerCandidate> people, DirectoryStatus directory) {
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

    record AccessPeriods(List<String> presets, String maximum, List<String> reminderOffsets) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OwnRequest(UUID id, UUID projectId, String projectName, GrantKind kind, RequestStatus status,
            Instant requestedAt, Instant decidedAt, String rejectionComment, String period, String requestedDuration,
            LocalDate requestedEndDate, UUID membershipId, Instant currentEndsAt, String justification) {
    }

    /** {@code offboardedAt}: the person's last offboarding, shown on every later request (ACC-7, DD-40). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Requester(UUID userId, String name, String tumId, String githubId, String githubLogin, URI avatarUrl,
            URI profileUrl, Instant offboardedAt) {
    }

    /** A membership of the requester, shown on the review without audit details (OVW-4). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OtherMembership(UUID projectId, String projectName, String organizationLogin, Role role,
            MembershipStatus status, Instant startsAt, Instant endsAt, Instant endedAt, EndReason endReason,
            boolean sameProject) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ReviewItem(UUID id, GrantKind kind, RequestStatus status, Instant requestedAt, Requester requester,
            String period, String requestedDuration, LocalDate requestedEndDate, LocalDate latestEndDate,
            Instant currentEndsAt, Instant conductAcceptedAt, String rejectionComment, String justification,
            List<OtherMembership> otherMemberships) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record GitHubMembership(GitHubState state, String orgLogin, String teamSlug, URI invitationUrl) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OwnMembership(UUID id, UUID projectId, String projectName, Role role, MembershipStatus status,
            Instant startsAt, Instant endsAt, Instant endedAt, EndReason endReason, GitHubMembership github) {
    }

    /** The state of a membership's access on GitHub (spec 009 FR-004). */
    enum ResourceState {
        QUEUED, INVITATION_SENT, IN_TEAM, PROBLEM, REMOVED
    }

    enum MemberSort {
        END, NAME, PROJECT
    }

    /** Filters of the member overview; {@code organization} and {@code project} also set its scope (spec 009). */
    record MemberFilter(String q, Role role, List<MembershipStatus> status, UUID organization, UUID project,
            LocalDate endsBefore, MemberSort sort, int page, int size) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MemberRow(UUID membershipId, UUID userId, String name, String tumId, String githubId, String githubLogin,
            URI avatarUrl, UUID organizationId, String organizationLogin, UUID projectId, String projectName, Role role,
            MembershipStatus status, ResourceState resourceState, String problem, Instant startsAt, Instant endsAt,
            Instant endedAt, EndReason endReason, boolean extensionPending) {
    }

    record MemberPage(List<MemberRow> items, long total, int page, int size) {
    }

    /**
     * A person Lanyard grants a project team to (DESIGN.md section 8.3): {@code ACTIVE} must be in the team;
     * {@code PROVISIONING} may be invited or in it, and is neither added nor removed by enforcement.
     */
    record ExpectedMember(UUID projectId, Role role, long githubUserId, String login, MembershipStatus status) {
    }

    record ConductHealth(URI sourceUrl, Instant fetchedAt, String lastError, Instant firstAttemptAt) {
    }

    Maintainer appoint(UUID project, String tumId, LocalDate endsAt, Caller caller);

    /** People whose TUM ID, name or email matches the text, for those who appoint maintainers (spec 019). */
    MaintainerCandidates maintainerCandidates(UUID project, String query, Caller caller);

    Maintainer renew(UUID project, UUID user, LocalDate endsAt, Caller caller);

    void remove(UUID project, UUID user, Caller caller);

    List<Maintainer> maintainers(UUID project);

    List<MaintainerRole> maintainerRoles(UUID user);

    List<UUID> activeMaintainers(UUID project);

    List<ActiveMember> activeProjectMembers(UUID project);

    List<String> maintainerNames(UUID project);

    int memberCount(UUID project);

    /** Pending requests and direct grants waiting for acceptance in the project. */
    int openRequestCount(UUID project);

    /** People with a pending or active membership in any project of the org. */
    int organizationMemberCount(UUID organization);

    OpenState openState(UUID project, boolean reasons);

    Conduct conduct();

    ConductHealth conductHealth();

    AccessPeriods accessPeriods();

    /** Exactly one of {@code duration} (a preset) and {@code endDate} (spec 008 FR-002). */
    OwnRequest request(UUID project, String conductSha256, Period duration, LocalDate endDate, String justification,
            Caller caller);

    OwnRequest requestExtension(UUID membership, String conductSha256, Period duration, LocalDate endDate,
            String justification, Caller caller);

    List<OwnRequest> ownRequests(Caller caller);

    OwnRequest ownRequest(UUID id, Caller caller);

    List<ReviewItem> review(UUID project, RequestStatus status, Caller caller);

    /** {@code endDate}, if given, replaces the requested period within the cap (spec 008 FR-006). */
    ReviewItem approve(UUID id, boolean pictureConfirmed, LocalDate endDate, Caller caller);

    ReviewItem reject(UUID id, String comment, Caller caller);

    List<OwnMembership> ownMemberships(Caller caller);

    /** The member overview; the caller's rights are checked by the controller through {@link PermissionCheck}. */
    MemberPage memberships(MemberFilter filter);

    /** The people expected in the project teams of an org, for enforcement (spec 010 FR-007). */
    List<ExpectedMember> expectedTeamMembers(UUID organization);

    /**
     * The GitHub user IDs of people Lanyard managed in the org before: an ended membership there and none pending or
     * active (spec 011 FR-004).
     */
    Set<Long> formerMembers(UUID organization);
}
