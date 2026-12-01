package de.tum.cit.aet.lanyard.provisioning.internal;

import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Org;
import static de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Repo;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class InstallationDirectory {

    private final JdbcClient sql;

    InstallationDirectory(JdbcClient sql) {
        this.sql = sql;
    }

    void register(long id, long org, String login) {
        sql.sql("UPDATE github_installation SET paused = true WHERE github_org_id = ? AND id <> ? AND NOT paused")
                .params(org, id).update();
        upsert(id, org, login, false);
    }

    void pause(long id, long org) {
        upsert(id, org, null, true);
    }

    private void upsert(long id, long org, String login, boolean paused) {
        sql.sql("""
                INSERT INTO github_installation (id, github_org_id, login, paused) VALUES (?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET paused = excluded.paused,
                    login = coalesce(excluded.login, github_installation.login)
                WHERE github_installation.paused <> excluded.paused
                    OR (excluded.login IS NOT NULL AND github_installation.login IS DISTINCT FROM excluded.login)
                """).params(id, org, login, paused).update();
    }

    Optional<Org> active(long org) {
        return sql
                .sql("SELECT github_org_id, login, id FROM github_installation WHERE github_org_id = ? AND NOT paused")
                .param(org).query((row, index) -> new Org(row.getLong(1), row.getString(2), row.getLong(3))).optional();
    }

    boolean isRegistered(long installation, long org) {
        return sql.sql(
                "SELECT EXISTS (SELECT 1 FROM github_installation WHERE id = ? AND github_org_id = ? AND NOT paused)")
                .params(installation, org).query(Boolean.class).single();
    }

    void repositoryRenamed(long org, long repo, String fullName) {
        sql.sql("""
                INSERT INTO github_repository_name(github_repo_id, github_org_id, full_name) VALUES (?, ?, ?)
                ON CONFLICT (github_repo_id) DO UPDATE SET github_org_id = excluded.github_org_id, full_name = excluded.full_name
                """)
                .params(repo, org, fullName).update();
    }

    Repo currentRepo(Org org, Repo repo) {
        if (repo == null) {
            return null;
        }
        return sql.sql("SELECT full_name FROM github_repository_name WHERE github_org_id = ? AND github_repo_id = ?")
                .params(org.id(), repo.id()).query(String.class).optional().map(name -> new Repo(repo.id(), name))
                .orElse(repo);
    }

    void rename(long org, String login) {
        sql.sql("UPDATE github_installation SET login = ? WHERE github_org_id = ?").params(login, org).update();
    }
}
