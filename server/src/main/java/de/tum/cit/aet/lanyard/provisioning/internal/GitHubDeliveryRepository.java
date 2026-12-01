package de.tum.cit.aet.lanyard.provisioning.internal;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.transaction.annotation.Transactional;

interface GitHubDeliveryRepository extends JpaRepository<GitHubDelivery, String> {

    // Native: ON CONFLICT DO NOTHING drops a concurrent duplicate (same id or body digest) without failing the request.
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO github_delivery(id, received_at, event, body, body_digest)
            VALUES (:id, :receivedAt, :event, CAST(:body AS jsonb), :bodyDigest)
            ON CONFLICT DO NOTHING
            """)
    void receive(String id, Instant receivedAt, String event, String body, byte[] bodyDigest);

    /** Open deliveries that are due, oldest first, skipping those another worker holds. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = ProvisioningTaskRepository.LOCK_TIMEOUT, value = ProvisioningTaskRepository.SKIP_LOCKED))
    @Query("""
            SELECT d FROM GitHubDelivery d
            WHERE d.processedAt IS NULL AND d.failedAt IS NULL AND (d.retryAt IS NULL OR d.retryAt <= :now)
            ORDER BY d.receivedAt, d.id
            """)
    List<GitHubDelivery> findDue(Instant now, Limit limit);

    /** Records a failed attempt unless another worker recorded one or finished the delivery first. */
    @Transactional
    @Modifying
    @Query("""
            UPDATE GitHubDelivery d SET d.attempts = :attempts, d.retryAt = :retryAt, d.failedAt = :failedAt
            WHERE d.id = :id AND d.attempts = :previousAttempts AND d.processedAt IS NULL AND d.failedAt IS NULL
            """)
    int recordFailure(String id, int previousAttempts, int attempts, Instant retryAt, Instant failedAt);

    @Transactional
    @Modifying
    @Query("""
            UPDATE GitHubDelivery d SET d.body = NULL
            WHERE d.body IS NOT NULL AND COALESCE(d.processedAt, d.failedAt) < :before
            """)
    int purgeBodies(Instant before);
}
