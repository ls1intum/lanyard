package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberFilter;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberPage;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberRow;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MemberSort;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.ResourceState;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Outcome;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Status;

/**
 * The member overview (spec 009): memberships filtered in the database, user data from {@link UserDirectory} and the
 * GitHub state from {@link ProvisioningCommands}, both read in one batch.
 */
@Component
class MemberQueries {

    static final int MAX_SIZE = 100;

    private final MembershipRepository memberships;

    private final GrantStore grants;

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final ProvisioningCommands provisioning;

    MemberQueries(MembershipRepository memberships, GrantStore grants, UserDirectory users, OrganizationCatalog catalog,
            ProvisioningCommands provisioning) {
        this.memberships = memberships;
        this.grants = grants;
        this.users = users;
        this.catalog = catalog;
        this.provisioning = provisioning;
    }

    @Transactional(readOnly = true)
    MemberPage find(MemberFilter filter) {
        if (filter.page() < 0 || filter.size() < 1 || filter.size() > MAX_SIZE) {
            throw DomainProblem.invalid("invalid_page");
        }
        List<UUID> matchingUsers = filter.q() == null || filter.q().isBlank() ? null : users.search(filter.q());
        if (matchingUsers != null && matchingUsers.isEmpty()) {
            return new MemberPage(List.of(), 0, filter.page(), filter.size());
        }
        var rows = memberships.findAll(specification(filter, matchingUsers)).stream().map(Membership::member).toList();
        var projects = new HashMap<UUID, OrganizationCatalog.Project>();
        Function<UUID, OrganizationCatalog.Project> project = id -> projects.computeIfAbsent(id, catalog::project);
        Map<UUID, UserDirectory.Account> accounts = new HashMap<>();
        Comparator<MembershipStore.Member> order = switch (filter.sort() == null ? MemberSort.END : filter.sort()) {
            case END ->
                Comparator.comparing(MembershipStore.Member::endsAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case PROJECT ->
                Comparator.comparing(member -> project.apply(member.project()).name().toLowerCase(Locale.ROOT));
            case NAME -> {
                // Sorting by name needs the names of every matching row.
                accounts.putAll(load(rows.stream().map(MembershipStore.Member::user).toList()));
                yield Comparator.comparing(member -> name(accounts.get(member.user())));
            }
        };
        var sorted = rows.stream().sorted(order.thenComparing(MembershipStore.Member::id)).toList();
        int from = (int) Math.min(sorted.size(), (long) filter.page() * filter.size());
        var page = sorted.subList(from, Math.min(sorted.size(), from + filter.size()));
        accounts.putAll(
                load(page.stream().map(MembershipStore.Member::user).filter(id -> !accounts.containsKey(id)).toList()));
        var additions = provisioning.latestAdditions(page.stream().map(MembershipStore.Member::id).toList());
        var items = page.stream().map(member -> {
            var account = accounts.get(member.user());
            var github = account == null ? null : account.github();
            var data = project.apply(member.project());
            var task = additions.get(member.id());
            ResourceState state = switch (member.status()) {
                case ACTIVE -> ResourceState.IN_TEAM;
                case ENDED -> ResourceState.REMOVED;
                case PROVISIONING -> task == null ? ResourceState.QUEUED
                        : task.status() == Status.FAILED ? ResourceState.PROBLEM
                                : task.result() != null && task.result().outcome() == Outcome.INVITED
                                        ? ResourceState.INVITATION_SENT
                                        : ResourceState.QUEUED;
            };
            String problem = state == ResourceState.PROBLEM && task.failure() != null ? task.failure().name() : null;
            return new MemberRow(member.id(), member.user(), account == null ? null : account.name(),
                    account == null ? null : account.tumId(), github == null ? null : github.id(),
                    github == null ? null : github.login(), github == null ? null : github.avatarUrl(),
                    data.organizationId(), data.organizationLogin(), data.id(), data.name(), member.role(),
                    member.status(), state, problem, member.startsAt(), member.endsAt(), member.endedAt(),
                    member.endReason(), grants.extensionPending(member.id()));
        }).toList();
        return new MemberPage(items, sorted.size(), filter.page(), filter.size());
    }

    private Map<UUID, UserDirectory.Account> load(List<UUID> ids) {
        return users.accounts(ids.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(UserDirectory.Account::id, Function.identity()));
    }

    private static String name(UserDirectory.Account account) {
        if (account == null) {
            return "";
        }
        return Objects.requireNonNullElse(account.name(), account.tumId()).toLowerCase(Locale.ROOT);
    }

    private static Specification<Membership> specification(MemberFilter filter, List<UUID> matchingUsers) {
        return (root, query, builder) -> {
            var conditions = new ArrayList<Predicate>();
            if (filter.organization() != null) {
                conditions.add(builder.equal(root.get("org"), filter.organization()));
            }
            if (filter.project() != null) {
                conditions.add(builder.equal(root.get("project"), filter.project()));
            }
            if (filter.role() != null) {
                conditions.add(builder.equal(root.get("role"), filter.role()));
            }
            var statuses = filter.status() == null || filter.status().isEmpty()
                    ? List.of(MembershipStatus.PROVISIONING, MembershipStatus.ACTIVE)
                    : filter.status();
            conditions.add(root.get("status").in(statuses));
            if (filter.endsBefore() != null) {
                Instant end = AccessDates.endOf(filter.endsBefore());
                conditions.add(builder.lessThanOrEqualTo(root.get("endsAt"), end));
            }
            if (matchingUsers != null) {
                conditions.add(root.get("user").in(matchingUsers));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }
}
