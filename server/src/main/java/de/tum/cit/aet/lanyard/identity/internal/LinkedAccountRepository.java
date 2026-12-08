package de.tum.cit.aet.lanyard.identity.internal;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

interface LinkedAccountRepository extends Repository<LinkedAccount, UUID> {

    boolean existsById(UUID userId);

    /** Unlinks by a platform admin (spec 018); frees the GitHub account for another link. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM LinkedAccount l WHERE l.userId = :userId")
    int deleteByUser(UUID userId);

    /** Returns 0 if the user or the GitHub account is already linked. */
    // Native: ON CONFLICT on the unique github_id turns a concurrent link of the same GitHub account into a 0.
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO linked_account(user_id, github_id, login, linked_at) VALUES (:userId, :githubId, :login, :at)
            ON CONFLICT DO NOTHING
            """)
    int insertIfAbsent(UUID userId, long githubId, String login, Instant at);
}
