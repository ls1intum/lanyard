package de.tum.cit.aet.lanyard.access.internal;

import static de.tum.cit.aet.lanyard.access.AccessWorkflow.EndReason;
import static de.tum.cit.aet.lanyard.access.AccessWorkflow.MembershipStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Role;
import de.tum.cit.aet.lanyard.platform.SqlTime;

@Component
class MembershipStore {

    private final JdbcClient sql;

    MembershipStore(JdbcClient sql) {
        this.sql = sql;
    }

    record Member(UUID id, UUID user, UUID org, UUID project, Role role, MembershipStatus status, UUID grant,
            Instant startsAt, Instant endsAt, Instant endedAt, EndReason endReason) {
    }

    UUID create(UUID user, UUID org, UUID project, UUID grant, Role role, Instant endsAt) {
        UUID id = UUID.randomUUID();
        sql.sql("""
                INSERT INTO membership (id,user_id,organization_id,project_id,role,status,grant_id,ends_at)
                VALUES (?,?,?,?,?,'PROVISIONING',?,?)
                """).params(id, user, org, project, role.name(), grant, SqlTime.utc(endsAt)).update();
        return id;
    }

    Optional<Member> open(UUID project, UUID user, Role role) {
        return sql
                .sql("SELECT * FROM membership WHERE project_id = ? AND user_id = ? AND role = ? AND status <> 'ENDED'")
                .params(project, user, role.name()).query(MembershipStore::map).optional();
    }

    Optional<Member> find(UUID id) {
        return sql.sql("SELECT * FROM membership WHERE id = ?").param(id).query(MembershipStore::map).optional();
    }

    List<Member> forUser(UUID user) {
        return sql.sql("SELECT * FROM membership WHERE user_id = ? ORDER BY starts_at DESC NULLS FIRST, id").param(user)
                .query(MembershipStore::map).list();
    }

    List<Member> maintainers(UUID project) {
        return sql.sql(
                "SELECT * FROM membership WHERE project_id = ? AND role = 'MAINTAINER' AND status <> 'ENDED' ORDER BY id")
                .param(project).query(MembershipStore::map).list();
    }

    boolean activeMaintainer(UUID project, UUID user, Instant now) {
        return sql.sql("""
                SELECT EXISTS (SELECT 1 FROM membership WHERE project_id = ? AND user_id = ?
                    AND role = 'MAINTAINER' AND status = 'ACTIVE' AND ends_at > ?)
                """).params(project, user, SqlTime.utc(now)).query(Boolean.class).single();
    }

    List<UUID> activeMaintainers(UUID project, Instant now) {
        return sql.sql("""
                SELECT user_id FROM membership WHERE project_id = ? AND role = 'MAINTAINER'
                    AND status = 'ACTIVE' AND ends_at > ? ORDER BY user_id
                """).params(project, SqlTime.utc(now)).query(UUID.class).list();
    }

    List<Member> waiting(UUID project, UUID user) {
        return sql.sql("""
                SELECT * FROM membership WHERE role = 'MAINTAINER' AND status = 'PROVISIONING'
                  AND (?::uuid IS NULL OR project_id = ?) AND (?::uuid IS NULL OR user_id = ?)
                ORDER BY user_id, id
                """).params(project, project, user, user).query(MembershipStore::map).list();
    }

    boolean remaining(UUID org, UUID user) {
        return sql.sql(
                "SELECT EXISTS(SELECT 1 FROM membership WHERE organization_id = ? AND user_id = ? AND status <> 'ENDED')")
                .params(org, user).query(Boolean.class).single();
    }

    int count(UUID project) {
        return sql.sql("SELECT count(DISTINCT user_id) FROM membership WHERE project_id = ? AND status <> 'ENDED'")
                .param(project).query(Integer.class).single();
    }

    void renew(UUID id, UUID grant, Instant end) {
        sql.sql("UPDATE membership SET grant_id = ?, ends_at = ? WHERE id = ?").params(grant, SqlTime.utc(end), id)
                .update();
    }

    void activate(UUID id, Instant started, Instant ends) {
        sql.sql("UPDATE membership SET status = 'ACTIVE', starts_at = ?, ends_at = ? WHERE id = ?")
                .params(SqlTime.utc(started), SqlTime.utc(ends), id).update();
    }

    void end(UUID id, Instant at, EndReason reason) {
        sql.sql("UPDATE membership SET status = 'ENDED', ended_at = ?, end_reason = ? WHERE id = ?")
                .params(SqlTime.utc(at), reason.name(), id).update();
    }

    List<UUID> due(Instant now, int limit) {
        return sql.sql("""
                SELECT id FROM membership WHERE status <> 'ENDED' AND ends_at <= ? ORDER BY ends_at, id LIMIT ?
                """).params(SqlTime.utc(now), limit).query(UUID.class).list();
    }

    private static Member map(ResultSet row, int index) throws SQLException {
        String reason = row.getString("end_reason");
        return new Member(row.getObject("id", UUID.class), row.getObject("user_id", UUID.class),
                row.getObject("organization_id", UUID.class), row.getObject("project_id", UUID.class),
                Role.valueOf(row.getString("role")), MembershipStatus.valueOf(row.getString("status")),
                row.getObject("grant_id", UUID.class), SqlTime.instant(row, "starts_at"),
                SqlTime.instant(row, "ends_at"), SqlTime.instant(row, "ended_at"),
                reason == null ? null : EndReason.valueOf(reason));
    }
}
