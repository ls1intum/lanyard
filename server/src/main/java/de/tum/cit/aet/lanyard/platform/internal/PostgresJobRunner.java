package de.tum.cit.aet.lanyard.platform.internal;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;

import javax.sql.DataSource;

import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.JobRunner;

@Component
class PostgresJobRunner implements JobRunner {

    private final DataSource source;

    private final JobRunRepository runs;

    private final Clock clock;

    PostgresJobRunner(DataSource source, JobRunRepository runs, Clock clock) {
        this.source = source;
        this.runs = runs;
        this.clock = clock;
    }

    @Override
    public void purgeOldRuns() {
        runs.deleteFinishedBefore(clock.instant().minus(Duration.ofDays(7)));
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
            JobRun run = runs.save(new JobRun(name, clock.instant()));
            boolean success = false;
            try {
                work.run();
                success = true;
                return true;
            }
            finally {
                run.finish(clock.instant(), success);
                runs.save(run);
                lock.rollback();
            }
        }
        catch (SQLException error) {
            throw new IllegalStateException("Could not run job " + name, error);
        }
    }
}
