package de.tum.cit.aet.lanyard.identity.internal;

import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import javax.naming.NamingException;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.identity.IdentityEvents;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Service
class Accounts implements UserDirectory {

    private static final System.Logger LOG = System.getLogger(Accounts.class.getName());

    private static final Duration ADMIN_CONTACT_AGE = Duration.ofHours(24);

    private static final int LOOKUP_LIMIT = 10;

    private final UserAccountRepository users;

    private final LinkedAccountRepository linkedAccounts;

    private final Clock clock;

    private final AuditLog audit;

    private final ApplicationEventPublisher events;

    private final NotificationPreferenceRepository preferences;

    private final TumDirectory directory;

    Accounts(UserAccountRepository users, LinkedAccountRepository linkedAccounts, Clock clock, AuditLog audit,
            ApplicationEventPublisher events, NotificationPreferenceRepository preferences, TumDirectory directory) {
        this.preferences = preferences;
        this.directory = directory;
        this.users = users;
        this.linkedAccounts = linkedAccounts;
        this.clock = clock;
        this.audit = audit;
        this.events = events;
    }

    static String normalize(String tumId) {
        if (tumId == null || tumId.isBlank() || tumId.trim().length() > 100) {
            throw DomainProblem.invalid("missing_tum_id");
        }
        return tumId.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public Account get(UUID id) {
        return users.findProfileById(id).map(UserAccountRepository.Profile::account)
                .orElseThrow(DomainProblem::notFound);
    }

    Optional<Account> byTumId(String tumId) {
        return users.findProfileByTumId(tumId).map(UserAccountRepository.Profile::account);
    }

    Optional<Account> byIdentity(String issuer, String subject, String tumId) {
        return users.findProfileByIdentity(issuer, subject, tumId).map(UserAccountRepository.Profile::account);
    }

    @Override
    public void lock(UUID id) {
        users.findLockedById(id).orElseThrow(DomainProblem::notFound);
    }

    @Override
    public Account findOrCreatePlaceholder(String tumId) {
        String normalized = normalize(tumId);
        users.insertPlaceholder(UUID.randomUUID(), normalized);
        return byTumId(normalized).orElseThrow();
    }

    @Transactional
    public Account signIn(String issuer, String subject, String tumId, String name, String email, boolean admin) {
        String normalized = normalize(tumId);
        int inserted = users.insertSignedIn(UUID.randomUUID(), normalized, issuer, subject);
        var account = users.findLockedByTumId(normalized).orElseThrow(Accounts::identityMismatch);
        boolean placeholder = inserted == 0 && account.unclaimed();
        if (!placeholder && !account.boundTo(issuer, subject)) {
            throw identityMismatch();
        }
        account.signIn(issuer, subject, name, email, clock.instant(), admin);
        try {
            users.flush();
        }
        catch (DataIntegrityViolationException error) {
            if (error.getCause() instanceof ConstraintViolationException violation
                    && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE) {
                // Another account already has this OIDC identity.
                throw identityMismatch();
            }
            throw error;
        }
        if (placeholder) {
            audit.append(new AuditLog.Event(account.id(), account.id(), "PLACEHOLDER_CLAIMED", null, null, null, null,
                    null, null));
        }
        audit.append(new AuditLog.Event(account.id(), account.id(), "SIGNED_IN", null, null, null, null, null, null));
        return get(account.id());
    }

    static DomainProblem identityMismatch() {
        return new DomainProblem(403, "identity_mismatch");
    }

    void clearAdminContact(UUID id) {
        users.clearAdminContact(id);
    }

    @Transactional
    public String link(UUID userId, long githubId, String login) {
        lock(userId);
        if (get(userId).github() != null) {
            return "already_linked";
        }
        if (linkedAccounts.insertIfAbsent(userId, githubId, login, clock.instant()) == 0) {
            return "account_taken";
        }
        audit.append(new AuditLog.Event(userId, userId, "GITHUB_LINKED", null, null, Long.toString(githubId), null,
                login, null));
        events.publishEvent(new IdentityEvents.GitHubLinked(userId));
        return "linked";
    }

    @Override
    @Transactional
    public Account confirmPicture(UUID id) {
        var account = users.findById(id).filter(candidate -> linkedAccounts.existsById(id))
                .orElseThrow(() -> DomainProblem.conflict("github_not_linked"));
        account.confirmPicture(clock.instant());
        return get(id);
    }

    @Override
    public List<Contact> platformAdminContacts() {
        return users.findByLastPlatformAdminTrueAndEmailNotNullAndLastSignInAtAfter(
                clock.instant().minus(ADMIN_CONTACT_AGE));
    }

    @Override
    public List<Contact> contacts(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return users.findByIdInAndEmailNotNull(ids);
    }

    @Override
    public List<MemberProfile> memberProfiles(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return users.findByIdIn(ids);
    }

    @Override
    public List<Account> accounts(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return users.findProfilesByIdIn(ids).stream().map(UserAccountRepository.Profile::account).toList();
    }

    @Override
    public List<UUID> search(String text) {
        String escaped = text.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_",
                "\\_");
        return users.search("%" + escaped + "%");
    }

    @Override
    public Lookup lookup(String text) {
        String query = text == null ? "" : text.strip();
        if (query.length() < 2 || query.length() > 100) {
            return new Lookup(List.of(),
                    directory.configured() ? DirectoryStatus.SEARCHED : DirectoryStatus.NOT_CONFIGURED);
        }
        String exact = query.toLowerCase(Locale.ROOT);
        var found = new LinkedHashMap<String, Found>();
        var ids = new LinkedHashSet<UUID>();
        byTumId(exact).ifPresent(account -> ids.add(account.id()));
        search(query).stream().limit(50).forEach(ids::add);
        for (var account : accounts(ids)) {
            found.put(account.tumId(), new Found(account.tumId(), account.name(), account.email(), account.id()));
        }
        DirectoryStatus status = DirectoryStatus.NOT_CONFIGURED;
        if (directory.configured()) {
            try {
                for (var person : directory.search(query)) {
                    found.merge(person.tumId(), new Found(person.tumId(), person.name(), person.email(), null),
                            (local, entry) -> new Found(local.tumId(),
                                    local.name() == null ? entry.name() : local.name(),
                                    local.email() == null ? entry.email() : local.email(), local.userId()));
                }
                status = DirectoryStatus.SEARCHED;
            }
            catch (NamingException | RuntimeException error) {
                LOG.log(System.Logger.Level.WARNING, "TUM directory search failed: " + error);
                status = DirectoryStatus.UNAVAILABLE;
            }
        }
        // The typed TUM ID first, then Lanyard's users, then the directory's people, each in the order found.
        var people = found.values().stream()
                .sorted(Comparator.comparing((Found person) -> !person.tumId().equals(exact))
                        .thenComparing(person -> person.userId() == null))
                .limit(LOOKUP_LIMIT).toList();
        return new Lookup(people, status);
    }

    @Override
    public List<Account> byGitHubIds(Collection<Long> githubIds) {
        if (githubIds.isEmpty()) {
            return List.of();
        }
        return users.findProfilesByGithubIdIn(githubIds).stream().map(UserAccountRepository.Profile::account).toList();
    }

    @Override
    public void markOffboarded(UUID id) {
        users.findLockedById(id).orElseThrow(DomainProblem::notFound).offboard(clock.instant());
    }

    @Override
    @Transactional
    public LinkedGitHubAccount unlinkGitHub(UUID id) {
        var user = users.findLockedById(id).orElseThrow(DomainProblem::notFound);
        var github = get(id).github();
        if (github == null) {
            throw DomainProblem.conflict("not_linked");
        }
        linkedAccounts.deleteByUser(id);
        user.resetPicture();
        return github;
    }

    @Override
    public List<Contact> recipients(Collection<UUID> ids, NotificationKind kind) {
        if (ids.isEmpty()) {
            return List.of();
        }
        var unique = new LinkedHashSet<>(ids);
        var off = kind == NotificationKind.ERROR ? Set.<UUID>of()
                : preferences.findByUserIdInAndKindAndEnabledFalse(unique, kind).stream()
                        .map(NotificationPreference::userId).collect(Collectors.toSet());
        return users.findByIdInAndEmailNotNull(unique).stream().filter(contact -> !off.contains(contact.id())).toList();
    }

    @Override
    public Map<NotificationKind, Boolean> emailSettings(UUID user) {
        var settings = new EnumMap<NotificationKind, Boolean>(NotificationKind.class);
        for (NotificationKind kind : NotificationKind.values()) {
            settings.put(kind, true);
        }
        preferences.findByUserId(user).forEach(preference -> settings.put(preference.kind(), preference.enabled()));
        return settings;
    }

    @Override
    @Transactional
    public Map<NotificationKind, Boolean> setEmailSettings(UUID user, Map<NotificationKind, Boolean> settings) {
        if (Boolean.FALSE.equals(settings.get(NotificationKind.ERROR))) {
            throw DomainProblem.invalid("error_mails_required");
        }
        var current = preferences.findByUserId(user).stream()
                .collect(Collectors.toMap(NotificationPreference::kind, preference -> preference));
        settings.forEach((kind, enabled) -> {
            if (kind == NotificationKind.ERROR || enabled == null) {
                return;
            }
            var existing = current.get(kind);
            if (existing != null) {
                existing.enabled(enabled);
            }
            else {
                preferences.save(new NotificationPreference(user, kind, enabled));
            }
        });
        return emailSettings(user);
    }
}
