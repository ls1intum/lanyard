package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.platform.SqlTime;

/** The load criteria that can be checked on the test stack: spec 009 SC-002 and spec 010 SC-004. */
class LoadIntegrationTest extends PhaseTwoIntegration {

    @Test
    void aPageOf100RowsLoadsInUnder500MillisecondsWith2000MembershipsSpec009Sc002() throws Exception {
        sql.sql("""
                INSERT INTO user_account (id, tum_id, name, email, last_platform_admin, last_sign_in_at)
                SELECT gen_random_uuid(), 'load' || g, 'Load Tester ' || g, 'load' || g || '@example.test', false, ?
                FROM generate_series(1, 2000) g
                """).param(SqlTime.utc(NOW)).update();
        sql.sql("""
                INSERT INTO linked_account (user_id, github_id, login, linked_at)
                SELECT id, 100000 + substring(tum_id from 5)::int, 'load-' || substring(tum_id from 5), ?
                FROM user_account WHERE tum_id LIKE 'load%'
                """).param(SqlTime.utc(NOW)).update();
        sql.sql("""
                INSERT INTO access_grant (id, user_id, project_id, origin, kind, status, requested_at, duration)
                SELECT gen_random_uuid(), id, ?, 'REQUESTED', 'NEW', 'APPROVED', ?, 'P4M'
                FROM user_account WHERE tum_id LIKE 'load%'
                """).params(project, SqlTime.utc(NOW)).update();
        sql.sql("""
                INSERT INTO membership (id, user_id, organization_id, project_id, role, status, grant_id, starts_at,
                    ends_at)
                SELECT gen_random_uuid(), g.user_id, ?, ?, 'DEVELOPER', 'ACTIVE', g.id, ?, ?
                FROM access_grant g JOIN user_account u ON u.id = g.user_id WHERE u.tum_id LIKE 'load%'
                """).params(org, project, SqlTime.utc(NOW), SqlTime.utc(NOW.plus(Duration.ofDays(120)))).update();
        assertThat(count("SELECT count(*) FROM membership WHERE organization_id = ?", org)).isGreaterThan(2000);
        var request = signed(get("/api/organizations/{id}/memberships", org).param("size", "100").param("sort", "name")
                .param("page", "3"), owner);
        mvc.perform(request).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(100));
        var times = new ArrayList<Long>();
        for (int i = 0; i < 5; i++) {
            long start = System.nanoTime();
            mvc.perform(request).andExpect(status().isOk());
            times.add(Duration.ofNanos(System.nanoTime() - start).toMillis());
        }
        times.sort(Long::compare);
        assertThat(times.get(2)).as("median of %s ms", times).isLessThan(500);
    }

    @Test
    void aCheckOf300RepositoriesStaysWithinHalfTheHourlyRateLimitSpec010Sc004() throws Exception {
        UPSTREAM.loadRepositories = 300;
        int before = UPSTREAM.calls.size();
        long start = System.nanoTime();
        UUID run = uuid(response(
                signed(body(post("/api/organizations/{id}/reconciliation-runs", org), Map.of("dryRun", true)), owner),
                202), "id");
        Duration took = Duration.ofNanos(System.nanoTime() - start);
        mvc.perform(signed(get("/api/reconciliation-runs/{id}", run), owner))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        int calls = UPSTREAM.calls.size() - before;
        // An installation may make 5,000 requests per hour; a check must use less than half.
        assertThat(calls).as("GitHub requests of one check").isGreaterThan(300).isLessThan(2_500);
        assertThat(took).isLessThan(Duration.ofMinutes(10));
    }
}
