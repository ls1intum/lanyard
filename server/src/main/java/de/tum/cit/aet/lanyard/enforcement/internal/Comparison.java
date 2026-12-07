package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.enforcement.Enforcement.FindingKind;
import static de.tum.cit.aet.lanyard.enforcement.Enforcement.SubjectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import de.tum.cit.aet.lanyard.access.AccessWorkflow.ExpectedMember;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CleanupMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Exemption;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionSubject;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Expectation;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.KnownTeam;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.MappedRepository;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Access;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.OrgSnapshot;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.PendingWork;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Repo;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.SnapshotRepository;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.SnapshotTeam;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Team;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;

/**
 * Compares what GitHub shows with what Lanyard expects and lists the findings (spec 010, findings table). Pure: no
 * reads, no writes. Owners are never a subject of an action (GA-12), exemptions are applied here only, and subjects
 * with pending provisioning work are left out of the run (FR-010).
 */
final class Comparison {

    /** What a run does with a finding. */
    enum Disposition {
        /** Queue {@code planned} when enforcing. */
        ACT,
        /** Report only. */
        REPORT,
        /** Kept by an exemption or a switched-off resource. */
        EXEMPT,
        /** Deleted by GitHub together with a parent team that a finding of its own deletes. */
        WITH_PARENT
    }

    record Item(FindingKind kind, SubjectType subjectType, Long subjectId, String subjectName, Repo repo, String found,
            Type planned, Disposition disposition, UUID exemptionId, UUID resourceId, Team team, User user,
            Long invitationId, String permission) {

        /** Deleting teams and removing collaborators (which also deletes their private forks) come first. */
        int priority() {
            if (planned == Type.DELETE_TEAM) {
                return 0;
            }
            if (planned == Type.REMOVE_COLLABORATOR || planned == Type.REMOVE_OUTSIDE_COLLABORATOR) {
                return 1;
            }
            return planned == null ? 3 : 2;
        }
    }

    record Result(List<Item> items, String failure) {
    }

    private final Expectation expectation;

    private final OrgSnapshot snapshot;

    private final List<ExpectedMember> expected;

    private final PendingWork pending;

    private final CleanupMode cleanup;

    private final Set<Long> former;

    private final Map<Long, Exemption> exemptTeams = new HashMap<>();

    private final Map<Long, Exemption> exemptUsers = new HashMap<>();

    private final Set<Long> owners;

    private final Map<Long, KnownTeam> known = new HashMap<>();

    private final Set<String> knownSlugs = new HashSet<>();

    /** Unknown teams that stay because a team below them stays. */
    private final Set<Long> kept = new HashSet<>();

    /** The exemption of a team below each kept team, whose repository roles GitHub derives from that team. */
    private final Map<Long, Exemption> keptForExemption = new HashMap<>();

    private final List<Item> items = new ArrayList<>();

    private Comparison(Expectation expectation, OrgSnapshot snapshot, List<ExpectedMember> expected,
            List<Exemption> exemptions, PendingWork pending, CleanupMode cleanup, Set<Long> former) {
        this.cleanup = cleanup;
        this.former = former;
        this.expectation = expectation;
        this.snapshot = snapshot;
        this.expected = expected;
        this.pending = pending;
        exemptions.stream().filter(Exemption::active)
                .forEach(exemption -> (exemption.subjectType() == ExemptionSubject.TEAM ? exemptTeams : exemptUsers)
                        .put(exemption.githubId(), exemption));
        owners = snapshot.owners().stream().map(User::id).collect(Collectors.toSet());
        expectation.teams().forEach(team -> {
            knownSlugs.add(team.slug().toLowerCase(Locale.ROOT));
            if (team.githubTeamId() != null) {
                known.put(team.githubTeamId(), team);
            }
        });
    }

    static Result compare(Expectation expectation, OrgSnapshot snapshot, List<ExpectedMember> expected,
            List<Exemption> exemptions, PendingWork pending) {
        return compare(expectation, snapshot, expected, exemptions, pending, CleanupMode.MANUAL, Set.of());
    }

    /**
     * With {@code AUTOMATIC} cleanup, org members without a membership whom Lanyard managed before ({@code former}) are
     * removed from the org (spec 011 FR-004); everyone else without a membership is reported.
     */
    static Result compare(Expectation expectation, OrgSnapshot snapshot, List<ExpectedMember> expected,
            List<Exemption> exemptions, PendingWork pending, CleanupMode cleanup, Set<Long> former) {
        return new Comparison(expectation, snapshot, expected, exemptions, pending, cleanup, former).run();
    }

    private Result run() {
        for (SnapshotTeam team : snapshot.teams()) {
            if (known.containsKey(team.id()) && team.parentId() != null) {
                // Deleting that parent would delete the project team (FR-012).
                return new Result(List.of(), "The project team " + team.slug() + " has a parent team on GitHub");
            }
        }
        teams();
        teamMembers();
        repositories();
        outsideCollaborators();
        orgInvitations();
        owners();
        membersWithoutProject();
        var sorted = new ArrayList<>(items);
        sorted.sort((left, right) -> Integer.compare(left.priority(), right.priority()));
        return new Result(List.copyOf(sorted), null);
    }

    private void teams() {
        Map<Long, SnapshotTeam> byId = snapshot.teams().stream()
                .collect(Collectors.toMap(SnapshotTeam::id, team -> team, (left, right) -> left));
        // A team stays when it is known, exempted, has pending work, or keeps such a team below it.
        for (SnapshotTeam team : snapshot.teams()) {
            if (known.containsKey(team.id()) || exemptTeams.containsKey(team.id()) || pendingTeam(team.slug())) {
                Long id = team.id();
                while (id != null && kept.add(id)) {
                    id = parent(byId, id);
                }
            }
            var exemption = exemptTeams.get(team.id());
            if (exemption != null) {
                for (Long id = parent(byId, team.id()); id != null; id = parent(byId, id)) {
                    keptForExemption.putIfAbsent(id, exemption);
                }
            }
        }
        for (SnapshotTeam team : snapshot.teams()) {
            if (known.containsKey(team.id()) || pendingTeam(team.slug())) {
                continue;
            }
            var exemption = exemptTeams.get(team.id());
            Team target = new Team(team.id(), team.slug(), null);
            if (exemption != null) {
                items.add(new Item(FindingKind.UNKNOWN_TEAM, SubjectType.TEAM, team.id(), team.slug(), null, null,
                        Type.DELETE_TEAM, Disposition.EXEMPT, exemption.id(), null, target, null, null, null));
            }
            else if (kept.contains(team.id())) {
                items.add(new Item(FindingKind.UNKNOWN_TEAM, SubjectType.TEAM, team.id(), team.slug(), null,
                        "keeps an exempted team below it", null, Disposition.REPORT, null, null, target, null, null,
                        null));
            }
            else {
                boolean withParent = team.parentId() != null && byId.containsKey(team.parentId())
                        && !kept.contains(team.parentId());
                items.add(new Item(FindingKind.UNKNOWN_TEAM, SubjectType.TEAM, team.id(), team.slug(), null,
                        withParent ? "child team" : null, Type.DELETE_TEAM,
                        withParent ? Disposition.WITH_PARENT : Disposition.ACT, null, null, target, null, null, null));
            }
        }
    }

    private static Long parent(Map<Long, SnapshotTeam> byId, Long id) {
        var team = byId.get(id);
        return team == null ? null : team.parentId();
    }

    private boolean pendingTeam(String slug) {
        String key = slug.toLowerCase(Locale.ROOT);
        // A project team whose CREATE_TEAM task is pending has no GitHub ID in Lanyard yet.
        boolean creating = expectation.teams().stream()
                .anyMatch(team -> team.githubTeamId() == null && team.slug().equalsIgnoreCase(key));
        return creating || pending.teamSlugs().stream().anyMatch(other -> other.equalsIgnoreCase(key));
    }

    private void teamMembers() {
        Map<Long, SnapshotTeam> byId = snapshot.teams().stream()
                .collect(Collectors.toMap(SnapshotTeam::id, team -> team, (left, right) -> left));
        for (KnownTeam team : known.values()) {
            var found = byId.get(team.githubTeamId());
            if (found == null) {
                continue;
            }
            Set<Long> present = found.members().stream().map(User::id).collect(Collectors.toSet());
            var mine = expected.stream()
                    .filter(member -> member.projectId().equals(team.projectId()) && member.role() == team.role())
                    .toList();
            Set<Long> tolerated = mine.stream().map(ExpectedMember::githubUserId).collect(Collectors.toSet());
            Team target = new Team(team.githubTeamId(), team.slug(), team.role().name());
            for (ExpectedMember member : mine) {
                if (member.status() == MembershipStatus.ACTIVE && !present.contains(member.githubUserId())
                        && !pending.users().contains(member.githubUserId())
                        && !owners.contains(member.githubUserId())) {
                    items.add(drift(team, target, new User(member.githubUserId(), member.login()), "missing",
                            Type.ADD_MEMBER));
                }
            }
            for (User member : found.members()) {
                if (!tolerated.contains(member.id()) && !pending.users().contains(member.id())
                        && !owners.contains(member.id())) {
                    items.add(drift(team, target, member, "member", Type.REMOVE_MEMBER));
                }
            }
        }
    }

    private Item drift(KnownTeam team, Team target, User user, String found, Type planned) {
        return new Item(FindingKind.TEAM_DRIFT, SubjectType.USER, user.id(), user.login(), null,
                found + " in " + team.slug(), planned, team.reconcile() ? Disposition.ACT : Disposition.EXEMPT, null,
                team.reconcile() ? null : team.projectId(), target, user, null, null);
    }

    private void repositories() {
        Map<Long, List<MappedRepository>> mapped = expectation.repositories().stream()
                .collect(Collectors.groupingBy(MappedRepository::githubRepoId));
        Set<Long> outside = snapshot.outsideCollaborators().stream().map(User::id).collect(Collectors.toSet());
        Map<Long, SnapshotTeam> teamsById = snapshot.teams().stream()
                .collect(Collectors.toMap(SnapshotTeam::id, team -> team, (left, right) -> left));
        boolean basePermissionReported = false;
        for (SnapshotRepository repository : snapshot.repositories()) {
            Repo repo = new Repo(repository.id(), repository.fullName());
            Set<UUID> projects = mapped.getOrDefault(repository.id(), List.of()).stream()
                    .map(MappedRepository::projectId).collect(Collectors.toSet());
            teamAccess(repository, repo, projects);
            Set<Long> viaTeams = new HashSet<>();
            for (Access team : repository.teams()) {
                var data = teamsById.get(team.id());
                if (data != null) {
                    data.members().forEach(member -> viaTeams.add(member.id()));
                }
            }
            Set<Long> direct = new HashSet<>();
            for (Access collaborator : repository.directCollaborators()) {
                direct.add(collaborator.id());
                if (owners.contains(collaborator.id()) || outside.contains(collaborator.id())
                        || pending.users().contains(collaborator.id())) {
                    continue;
                }
                var user = new User(collaborator.id(), collaborator.name());
                var exemption = exemptUsers.get(collaborator.id());
                items.add(new Item(FindingKind.UNMANAGED_COLLABORATOR, SubjectType.USER, user.id(), user.login(), repo,
                        collaborator.permission(), Type.REMOVE_COLLABORATOR,
                        exemption == null ? Disposition.ACT : Disposition.EXEMPT,
                        exemption == null ? null : exemption.id(), null, null, user, null, null));
            }
            for (var invitation : repository.invitations()) {
                if (owners.contains(invitation.userId()) || pending.users().contains(invitation.userId())) {
                    continue;
                }
                var user = new User(invitation.userId(), invitation.login());
                var exemption = exemptUsers.get(invitation.userId());
                items.add(new Item(FindingKind.UNMANAGED_INVITATION, SubjectType.USER, user.id(), user.login(), repo,
                        invitation.role(), Type.CANCEL_REPO_INVITATION,
                        exemption == null ? Disposition.ACT : Disposition.EXEMPT,
                        exemption == null ? null : exemption.id(), null, null, user, invitation.id(), null));
            }
            if (!basePermissionReported) {
                for (Access collaborator : repository.allCollaborators()) {
                    if (!owners.contains(collaborator.id()) && !direct.contains(collaborator.id())
                            && !viaTeams.contains(collaborator.id()) && !outside.contains(collaborator.id())) {
                        // Only the org base permission gives this access (OD-1001).
                        items.add(new Item(FindingKind.BASE_PERMISSION, SubjectType.ORG, null,
                                expectation.org().login(), repo, collaborator.permission(), null, Disposition.REPORT,
                                null, null, null, null, null, null));
                        basePermissionReported = true;
                        break;
                    }
                }
            }
        }
    }

    private void teamAccess(SnapshotRepository repository, Repo repo, Set<UUID> projects) {
        Set<Long> present = new HashSet<>();
        for (Access access : repository.teams()) {
            present.add(access.id());
            var team = known.get(access.id());
            if (team == null) {
                var exemption = exemptTeams.get(access.id());
                if (exemption == null && kept.contains(access.id())) {
                    // A team that stays for a team below it would keep this access (FR-006), unless the exempted
                    // team below it gets its repository roles through it (FR-013).
                    exemption = keptForExemption.get(access.id());
                    items.add(new Item(FindingKind.UNMANAGED_TEAM_ACCESS, SubjectType.TEAM, access.id(), access.name(),
                            repo, access.permission(), Type.REMOVE_TEAM_REPO,
                            exemption == null ? Disposition.ACT : Disposition.EXEMPT,
                            exemption == null ? null : exemption.id(), null, new Team(access.id(), access.name(), null),
                            null, null, null));
                }
                else if (exemption != null) {
                    items.add(new Item(FindingKind.UNMANAGED_TEAM_ACCESS, SubjectType.TEAM, access.id(), access.name(),
                            repo, access.permission(), Type.REMOVE_TEAM_REPO, Disposition.EXEMPT, exemption.id(), null,
                            new Team(access.id(), access.name(), null), null, null, null));
                }
                // Other unknown teams lose this access with the team.
                continue;
            }
            Team target = new Team(team.githubTeamId(), team.slug(), team.role().name());
            if (!projects.contains(team.projectId())) {
                items.add(new Item(FindingKind.UNMANAGED_TEAM_ACCESS, SubjectType.TEAM, access.id(), team.slug(), repo,
                        access.permission(), Type.REMOVE_TEAM_REPO,
                        team.reconcile() ? Disposition.ACT : Disposition.EXEMPT, null,
                        team.reconcile() ? null : team.projectId(), target, null, null, null));
            }
            else if (!fixedRole(team.role()).equals(access.permission())) {
                items.add(roleDrift(team, target, repo, access.permission()));
            }
        }
        for (KnownTeam team : known.values()) {
            if (projects.contains(team.projectId()) && !present.contains(team.githubTeamId())
                    && !pendingTeam(team.slug())) {
                items.add(
                        roleDrift(team, new Team(team.githubTeamId(), team.slug(), team.role().name()), repo, "none"));
            }
        }
    }

    private Item roleDrift(KnownTeam team, Team target, Repo repo, String found) {
        return new Item(FindingKind.TEAM_DRIFT, SubjectType.TEAM, team.githubTeamId(), team.slug(), repo, found,
                Type.SET_TEAM_REPO_ROLE, team.reconcile() ? Disposition.ACT : Disposition.EXEMPT, null,
                team.reconcile() ? null : team.projectId(), target, null, null, fixedRole(team.role()));
    }

    static String fixedRole(Role role) {
        return role == Role.DEVELOPER ? "push" : "maintain";
    }

    private void outsideCollaborators() {
        for (User user : snapshot.outsideCollaborators()) {
            if (owners.contains(user.id()) || pending.users().contains(user.id())) {
                continue;
            }
            var exemption = exemptUsers.get(user.id());
            items.add(new Item(FindingKind.OUTSIDE_COLLABORATOR, SubjectType.USER, user.id(), user.login(), null, null,
                    Type.REMOVE_OUTSIDE_COLLABORATOR, exemption == null ? Disposition.ACT : Disposition.EXEMPT,
                    exemption == null ? null : exemption.id(), null, null, user, null, null));
        }
    }

    private void orgInvitations() {
        Set<String> lanyard = expected.stream().map(member -> member.login().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        for (var invitation : snapshot.invitations()) {
            String login = invitation.login();
            if (login != null && lanyard.contains(login.toLowerCase(Locale.ROOT))
                    || owners.contains(invitation.userId())) {
                continue;
            }
            boolean member = "direct_member".equals(invitation.role());
            items.add(new Item(FindingKind.UNMANAGED_INVITATION, SubjectType.USER, null, login, null, invitation.role(),
                    member ? Type.CANCEL_ORG_INVITATION : null, member ? Disposition.ACT : Disposition.REPORT, null,
                    null, null, null, invitation.id(), null));
        }
    }

    private void owners() {
        snapshot.owners().forEach(owner -> items.add(new Item(FindingKind.ORG_OWNER, SubjectType.USER, owner.id(),
                owner.login(), null, "owner", null, Disposition.REPORT, null, null, null, owner, null, null)));
    }

    private void membersWithoutProject() {
        Set<Long> withProject = expected.stream().map(ExpectedMember::githubUserId).collect(Collectors.toSet());
        for (User member : snapshot.members()) {
            if (!owners.contains(member.id()) && !withProject.contains(member.id())) {
                boolean remove = cleanup == CleanupMode.AUTOMATIC && former.contains(member.id())
                        && !pending.users().contains(member.id());
                items.add(new Item(FindingKind.ORG_MEMBER_WITHOUT_PROJECT, SubjectType.USER, member.id(),
                        member.login(), null, former.contains(member.id()) ? "managed by Lanyard before" : "member",
                        remove ? Type.REMOVE_FROM_ORG : null, remove ? Disposition.ACT : Disposition.REPORT, null, null,
                        null, member, null, null));
            }
        }
    }
}
