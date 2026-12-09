package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface OutboxMailRepository extends JpaRepository<OutboxMail, Long> {

    @Query("""
            SELECT m FROM OutboxMail m WHERE m.sentAt IS NULL AND m.droppedAt IS NULL AND m.nextAttemptAt <= :now
            ORDER BY m.nextAttemptAt, m.id
            """)
    List<OutboxMail> findDue(Instant now, Limit limit);

    /** Mails still waiting are kept: they are dropped after 24 hours and then deleted. */
    @Modifying
    @Query("""
            DELETE FROM OutboxMail m WHERE m.createdAt < :before AND (m.sentAt IS NOT NULL OR m.droppedAt IS NOT NULL)
            """)
    int deleteFinishedBefore(Instant before);
}
