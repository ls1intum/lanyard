package de.tum.cit.aet.lanyard.platform.internal;

import java.sql.SQLException;
import java.time.Clock;

import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.platform.SqlTime;

@Component
class PostgresJobRunner implements JobRunner {

    private final DataSource source;

    private final JdbcClient sql;

    private final Clock clock;

    PostgresJobRunner(DataSource source, JdbcClient sql, Clock clock) {
        this.source = source;
        this.sql = sql;
        this.clock = clock;
    }

    @Override
    public void purgeOldRuns() {
        sql.sql("DELETE FROM job_run WHERE finished_at < ?")
                .param(SqlTime.utc(clock.instant().minus(java.time.Duration.ofDays(7)))).update();
    }

    @Override
    public boolean run(String name, Runnable work) {
        try (var lock = source.getConnection()) {
            lock.setAutoCommit(false);
            try (var statement = lock.prepareStatement("SELECT pg_try_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, name);
                try (var result = statement.executeQuery()) {
                    if (!result.next() || !result.getBoolean(1)) {
                        return false;
                    }
                }
            }
            long run = sql.sql("INSERT INTO job_run(name, started_at) VALUES (?, ?) RETURNING id")
                    .params(name, SqlTime.utc(clock.instant())).query(Long.class).single();
            boolean success = false;
            try {
                work.run();
                success = true;
                return true;
            }
            finally {
                sql.sql("UPDATE job_run SET finished_at = ?, succeeded = ? WHERE id = ?")
                        .params(SqlTime.utc(clock.instant()), success, run).update();
                lock.rollback();
            }
        }
        catch (SQLException error) {
            throw new IllegalStateException("Could not run job " + name, error);
        }
    }
}
