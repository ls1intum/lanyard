package de.tum.cit.aet.lanyard.access.internal;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.JobRunner;

@Component
class ExpiryJob {

    private final JobRunner jobs;

    private final MembershipStore members;

    private final MembershipLifecycle lifecycle;

    private final Clock clock;

    ExpiryJob(JobRunner jobs, MembershipStore members, MembershipLifecycle lifecycle, Clock clock) {
        this.jobs = jobs;
        this.members = members;
        this.lifecycle = lifecycle;
        this.clock = clock;
    }

    private static final int BATCH_SIZE = 100;

    void run() {
        jobs.run("expiry", () -> {
            List<UUID> due;
            do {
                due = members.due(clock.instant(), BATCH_SIZE);
                due.forEach(lifecycle::expire);
            }
            while (due.size() == BATCH_SIZE);
        });
    }
}
