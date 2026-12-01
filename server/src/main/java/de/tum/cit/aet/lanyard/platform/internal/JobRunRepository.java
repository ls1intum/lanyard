package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface JobRunRepository extends JpaRepository<JobRun, Long> {

    @Transactional
    @Modifying
    @Query("DELETE FROM JobRun run WHERE run.finishedAt < :before")
    int deleteFinishedBefore(Instant before);
}
