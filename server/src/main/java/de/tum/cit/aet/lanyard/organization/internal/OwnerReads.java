package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationState;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrgAdmin;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrgAdmins;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.OrganizationRef;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.User;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningEvents;

/**
 * Reads the owners of each org from GitHub, stores them and answers who is an org admin (spec 007). A stored list
 * grants rights only while the org is {@code READY} and the last successful read is at most 24 hours old (OD-702).
 */
@Component
class OwnerReads {

    private static final System.Logger LOG = System.getLogger(OwnerReads.class.getName());

    static final Duration MAX_AGE = Duration.ofHours(24);

    static final Duration DEBOUNCE = Duration.ofMinutes(3);

    private static final Set<String> MEMBER_ACTIONS = Set.of("member_added", "member_removed");

    private final CatalogQueries catalog;

    private final GitHubOrganizationRepository orgs;

    private final GitHubOrgOwnerRepository owners;

    private final ProvisioningCommands github;

    private final UserDirectory users;

    private final AuditLog audit;

    private final Clock clock;

    private final TransactionTemplate transactions;

    /** Orgs with an {@code organization} webhook since their last read, by the time of the latest event. */
    private final Map<UUID, Instant> stale = new ConcurrentHashMap<>();

    OwnerReads(CatalogQueries catalog, GitHubOrganizationRepository orgs, GitHubOrgOwnerRepository owners,
            ProvisioningCommands github, UserDirectory users, AuditLog audit, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.catalog = catalog;
        this.orgs = orgs;
        this.owners = owners;
        this.github = github;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** Reads and stores the owners; does nothing for an org without a verified installation. */
    void read(UUID orgId) {
        var org = catalog.org(orgId);
        if (org.state() != OrganizationState.READY || org.installationId() == null) {
            return;
        }
        List<User> current = github.listOwners(org.installationId(), org.login());
        transactions.executeWithoutResult(status -> store(orgId, current));
    }

    /** Reads after a verification; a failed read leaves the stored owners as they are. */
    void readQuietly(UUID orgId) {
        try {
            read(orgId);
        }
        catch (RuntimeException error) {
            LOG.log(System.Logger.Level.WARNING, "Owner read failed: org={0}, error={1}", orgId,
                    error.getClass().getSimpleName());
        }
    }

    void readAll() {
        catalog.orgs().stream().filter(org -> org.state() == OrganizationState.READY)
                .forEach(org -> readQuietly(org.id()));
    }

    void readStale() {
        Instant due = clock.instant().minus(DEBOUNCE);
        stale.forEach((org, at) -> {
            if (!at.isAfter(due) && stale.remove(org, at)) {
                readQuietly(org);
            }
        });
    }

    @EventListener
    public void githubChanged(ProvisioningEvents.GitHubChanged event) {
        if ("organization".equals(event.event()) && MEMBER_ACTIONS.contains(event.action())) {
            catalog.orgByGitHubId(event.orgId()).ifPresent(org -> stale.put(org.id(), clock.instant()));
        }
    }

    private void store(UUID orgId, List<User> current) {
        catalog.lockOrg(orgId);
        var stored = owners.findByOrganizationIdOrderByLogin(orgId).stream()
                .collect(Collectors.toMap(GitHubOrgOwner::githubUserId, Function.identity()));
        var wanted = current.stream().collect(Collectors.toMap(User::id, User::login, (left, right) -> left));
        var changed = new ArrayList<Long>();
        changed.addAll(wanted.keySet().stream().filter(id -> !stored.containsKey(id)).toList());
        changed.addAll(stored.keySet().stream().filter(id -> !wanted.containsKey(id)).toList());
        var linked = users.byGitHubIds(changed).stream()
                .collect(Collectors.toMap(account -> Long.parseLong(account.github().id()), UserDirectory.Account::id));
        for (var owner : stored.values()) {
            if (!wanted.containsKey(owner.githubUserId())) {
                owners.delete(owner);
                append(orgId, "ORG_ADMIN_REMOVED", owner.githubUserId(), owner.login(), linked);
            }
            else if (!owner.login().equals(wanted.get(owner.githubUserId()))) {
                owner.rename(wanted.get(owner.githubUserId()));
            }
        }
        wanted.forEach((id, login) -> {
            if (!stored.containsKey(id)) {
                owners.save(new GitHubOrgOwner(orgId, id, login));
                append(orgId, "ORG_ADMIN_ADDED", id, login, linked);
            }
        });
        orgs.findById(orgId).orElseThrow(DomainProblem::notFound).ownersRead(clock.instant());
    }

    private void append(UUID org, String action, long githubId, String login, Map<Long, UUID> linked) {
        audit.append(new AuditLog.Event(null, linked.get(githubId), action, org, null, login, null, null,
                Long.toString(githubId)));
    }

    boolean current(CatalogQueries.Organization org) {
        return org.state() == OrganizationState.READY && org.ownersReadAt() != null
                && clock.instant().isBefore(org.ownersReadAt().plus(MAX_AGE));
    }

    boolean isOwner(UUID orgId, long githubUserId) {
        return owners.existsByOrganizationIdAndGithubUserId(orgId, githubUserId) && current(catalog.org(orgId));
    }

    List<OrganizationRef> ownedOrgs(long githubUserId) {
        return owners.findByGithubUserId(githubUserId).stream().map(owner -> catalog.org(owner.organizationId()))
                .filter(this::current).map(org -> new OrganizationRef(org.id(), org.login()))
                .sorted(Comparator.comparing(ref -> ref.login().toLowerCase(Locale.ROOT))).toList();
    }

    OrgAdmins owners(UUID orgId) {
        var org = catalog.org(orgId);
        var stored = owners.findByOrganizationIdOrderByLogin(orgId);
        var linked = users.byGitHubIds(stored.stream().map(GitHubOrgOwner::githubUserId).toList()).stream()
                .collect(Collectors.toMap(account -> Long.parseLong(account.github().id()), Function.identity()));
        var list = stored.stream().map(owner -> {
            var account = linked.get(owner.githubUserId());
            return new OrgAdmin(owner.githubUserId(), owner.login(),
                    URI.create("https://avatars.githubusercontent.com/u/" + owner.githubUserId()),
                    account == null ? null : account.id(), account == null ? null : account.name(),
                    account == null ? null : account.tumId());
        }).toList();
        return new OrgAdmins(list, org.ownersReadAt(), current(org));
    }

    /** The Lanyard users who are org admins now: linked owners of a current list. */
    List<UUID> adminUsers(UUID orgId) {
        var admins = owners(orgId);
        if (!admins.current()) {
            return List.of();
        }
        return admins.owners().stream().map(OrgAdmin::userId).filter(Objects::nonNull).toList();
    }
}
