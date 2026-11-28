package de.tum.cit.aet.lanyard.identity.internal;

import de.tum.cit.aet.lanyard.identity.*;
import de.tum.cit.aet.lanyard.platform.*;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Accounts implements UserDirectory {
    private final JdbcClient sql;
    private final Clock clock;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;

    Accounts(JdbcClient sql, Clock clock, AuditLog audit, ApplicationEventPublisher events) {
        this.sql = sql;
        this.clock = clock;
        this.audit = audit;
        this.events = events;
    }

    private static final String PROFILE = """
            SELECT u.*, g.github_id, g.login, g.linked_at
            FROM user_account u LEFT JOIN linked_account g ON g.user_id = u.id
            """;

    static String normalize(String tumId) {
        if (tumId == null || tumId.isBlank() || tumId.trim().length() > 100) {
            throw DomainProblem.invalid("missing_tum_id");
        }
        return tumId.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public Account get(UUID id) {
        return sql.sql(PROFILE + " WHERE u.id = ?").param(id).query(Accounts::map).optional()
                .orElseThrow(DomainProblem::notFound);
    }

    Optional<Account> byTumId(String tumId) {
        return sql.sql(PROFILE + " WHERE u.tum_id = ?").param(tumId).query(Accounts::map).optional();
    }

    @Override
    public void lock(UUID id) {
        sql.sql("SELECT id FROM user_account WHERE id = ? FOR UPDATE").param(id).query(UUID.class)
                .optional().orElseThrow(DomainProblem::notFound);
    }

    @Override
    public Account findOrCreatePlaceholder(String tumId) {
        String normalized = normalize(tumId);
        sql.sql("INSERT INTO user_account(id, tum_id) VALUES (?, ?) ON CONFLICT (tum_id) DO NOTHING")
                .params(UUID.randomUUID(), normalized).update();
        return byTumId(normalized).orElseThrow();
    }

    @Transactional
    public Account signIn(String tumId, String name, String email, boolean admin) {
        String normalized = normalize(tumId);
        int inserted = sql.sql("""
                INSERT INTO user_account(id, tum_id, last_sign_in_at) VALUES (?, ?, ?)
                ON CONFLICT (tum_id) DO NOTHING
                """).params(UUID.randomUUID(), normalized, SqlTime.utc(clock.instant())).update();
        Account account = byTumId(normalized).orElseThrow();
        lock(account.id());
        boolean placeholder = inserted == 0 && get(account.id()).lastSignInAt() == null;
        sql.sql("""
                UPDATE user_account SET name = ?, email = ?, last_sign_in_at = ?, last_platform_admin = ? WHERE id = ?
                """).params(name, email, SqlTime.utc(clock.instant()), admin, account.id()).update();
        if (placeholder) {
            audit.append(new AuditLog.Event(account.id(), account.id(), "PLACEHOLDER_CLAIMED",
                    null, null, normalized, null, null, null));
        }
        return get(account.id());
    }

    @Transactional
    public String link(UUID userId, long githubId, String login) {
        lock(userId);
        if (get(userId).github() != null) {
            return "already_linked";
        }
        int inserted = sql.sql("""
                INSERT INTO linked_account(user_id, github_id, login, linked_at) VALUES (?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """).params(userId, githubId, login, SqlTime.utc(clock.instant())).update();
        if (inserted == 0) {
            return "account_taken";
        }
        audit.append(new AuditLog.Event(userId, userId, "GITHUB_LINKED", null, null, Long.toString(githubId),
                null, login, null));
        events.publishEvent(new IdentityEvents.GitHubLinked(userId));
        return "linked";
    }

    @Override
    public Account confirmPicture(UUID id) {
        int updated = sql.sql("""
                UPDATE user_account SET picture_confirmed_at = ? WHERE id = ?
                AND EXISTS (SELECT 1 FROM linked_account WHERE user_id = ?)
                """).params(SqlTime.utc(clock.instant()), id, id).update();
        if (updated == 0) {
            throw DomainProblem.conflict("github_not_linked");
        }
        return get(id);
    }

    @Override
    public List<Contact> platformAdminContacts() {
        return sql.sql("SELECT id, name, email FROM user_account WHERE last_platform_admin AND email IS NOT NULL")
                .query(Contact.class).list();
    }

    @Override
    public List<Contact> contacts(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return sql.sql("SELECT id, name, email FROM user_account WHERE id IN (:ids) AND email IS NOT NULL")
                .param("ids", ids).query(Contact.class).list();
    }

    private static Account map(ResultSet row, int index) throws SQLException {
        long githubId = row.getLong("github_id");
        var github = githubId == 0 ? null : new LinkedGitHubAccount(Long.toString(githubId),
                row.getString("login"), URI.create("https://avatars.githubusercontent.com/u/" + githubId),
                SqlTime.instant(row, "linked_at"));
        return new Account(row.getObject("id", UUID.class), row.getString("tum_id"), row.getString("name"),
                row.getString("email"), SqlTime.instant(row, "last_sign_in_at"),
                SqlTime.instant(row, "picture_confirmed_at"), github);
    }
}
