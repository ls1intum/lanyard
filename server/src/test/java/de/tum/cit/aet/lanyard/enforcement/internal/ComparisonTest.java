package de.tum.cit.aet.lanyard.enforcement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.access.AccessWorkflow.ExpectedMember;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import de.tum.cit.aet.lanyard.enforcement.Enforcement.FindingKind;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.EnforcementMode;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Exemption;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionSubject;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Expectation;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.KnownTeam;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.MappedRepository;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Access;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.OrgSnapshot;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.PendingWork;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.SnapshotRepository;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.SnapshotTeam;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Type;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;

class ComparisonTest {

    private static final UUID PROJECT = UUID.randomUUID();

    private static final User OWNER = new User(1, "owner");

    private static final User STUDENT = new User(2, "student");

    private final Expectation expectation = new Expectation(UUID.randomUUID(), new Org(1000, "sandbox", 5000),
            EnforcementMode.ENFORCING,
            List.of(new KnownTeam(PROJECT, "Alpha", Role.DEVELOPER, 10L, "alpha-developers", true),
                    new KnownTeam(PROJECT, "Alpha", Role.MAINTAINER, 11L, "alpha-maintainers", true)),
            List.of(new MappedRepository(PROJECT, 41, "sandbox/first")));

    private final List<ExpectedMember> expected = List
            .of(new ExpectedMember(PROJECT, Role.DEVELOPER, 2, "student", MembershipStatus.ACTIVE));

    @Test
    void ownersArePendingWorkIsSkippedAndExemptedChildrenKeepTheirParent() {
        var teams = List.of(team(10, "alpha-developers", null, STUDENT, OWNER), team(11, "alpha-maintainers", null),
                team(20, "parent", null), team(21, "exempt-child", 20L), team(30, "plain", null),
                team(31, "plain-child", 30L), team(40, "pending", null));
        var first = new SnapshotRepository(41, "sandbox/first",
                List.of(new Access(10, "alpha-developers", "push"), new Access(11, "alpha-maintainers", "maintain")),
                List.of(new Access(1, "owner", "admin"), new Access(3, "busy", "write")), List.of(), List.of());
        var snapshot = new OrgSnapshot(teams, List.of(first), List.of(OWNER), List.of(OWNER, STUDENT), List.of(),
                List.of());
        var exemption = new Exemption(UUID.randomUUID(), expectation.organizationId(), ExemptionSubject.TEAM, 21,
                "exempt-child", LocalDate.parse("2027-03-31"), Instant.parse("2027-03-31T22:00:00Z"), "legacy",
                UUID.randomUUID(), Instant.EPOCH, null, true, false);
        var result = Comparison.compare(expectation, snapshot, expected, List.of(exemption),
                new PendingWork(Set.of(3L), Set.of("pending")));
        assertThat(result.failure()).isNull();
        var items = result.items();
        assertThat(items).noneMatch(item -> item.user() != null && item.user().id() == 1 && item.planned() != null);
        assertThat(items).noneMatch(item -> "busy".equals(item.subjectName()) || "pending".equals(item.subjectName()));
        assertThat(items).filteredOn(item -> "parent".equals(item.subjectName())).singleElement()
                .satisfies(item -> assertThat(item.disposition()).isEqualTo(Comparison.Disposition.REPORT));
        assertThat(items).filteredOn(item -> "exempt-child".equals(item.subjectName())).singleElement()
                .satisfies(item -> assertThat(item.disposition()).isEqualTo(Comparison.Disposition.EXEMPT));
        assertThat(items).filteredOn(item -> "plain".equals(item.subjectName())).singleElement()
                .satisfies(item -> assertThat(item.planned()).isEqualTo(Type.DELETE_TEAM));
        assertThat(items).filteredOn(item -> "plain-child".equals(item.subjectName())).singleElement()
                .satisfies(item -> assertThat(item.disposition()).isEqualTo(Comparison.Disposition.WITH_PARENT));
        assertThat(items.getFirst().planned()).isEqualTo(Type.DELETE_TEAM);
        assertThat(items).filteredOn(item -> item.kind() == FindingKind.ORG_OWNER).hasSize(1);
        assertThat(items).noneMatch(item -> item.kind() == FindingKind.TEAM_DRIFT);
    }

    @Test
    void knownTeamBelowAnotherTeamFailsTheRun() {
        var snapshot = new OrgSnapshot(List.of(team(10, "alpha-developers", 99L), team(99, "umbrella", null)),
                List.of(), List.of(), List.of(), List.of(), List.of());
        assertThat(Comparison.compare(expectation, snapshot, expected, List.of(), new PendingWork(Set.of(), Set.of()))
                .failure()).contains("alpha-developers");
    }

    private static SnapshotTeam team(long id, String slug, Long parent, User... members) {
        return new SnapshotTeam(id, slug, slug, parent, List.of(members));
    }
}
