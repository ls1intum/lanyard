package de.tum.cit.aet.lanyard.identity.internal;

import java.net.URI;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.identity.UserDirectory.Account;
import de.tum.cit.aet.lanyard.identity.UserDirectory.Contact;
import de.tum.cit.aet.lanyard.identity.UserDirectory.LinkedGitHubAccount;
import de.tum.cit.aet.lanyard.identity.UserDirectory.MemberProfile;

/**
 * Reads return projections, not entities: a read after a lock then sees the latest committed row rather than an
 * entity loaded earlier in the transaction.
 */
interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    String PROFILE = """
            SELECT u.id, u.tumId, u.name,
                u.email, u.lastSignInAt, u.pictureConfirmedAt, u.offboardedAt, g.githubId, g.login, g.linkedAt
            FROM UserAccount u LEFT JOIN LinkedAccount g ON g.userId = u.id
            """;

    @Query(PROFILE + "WHERE u.id = :id")
    Optional<Profile> findProfileById(UUID id);

    @Query(PROFILE + "WHERE g.githubId IN :githubIds")
    List<Profile> findProfilesByGithubIdIn(Collection<Long> githubIds);

    @Query(PROFILE + "WHERE u.id IN :ids")
    List<Profile> findProfilesByIdIn(Collection<UUID> ids);

    @Query("""
            SELECT u.id FROM UserAccount u LEFT JOIN LinkedAccount g ON g.userId = u.id
            WHERE lower(u.tumId) LIKE :pattern ESCAPE '\\' OR lower(u.name) LIKE :pattern ESCAPE '\\'
                OR lower(g.login) LIKE :pattern ESCAPE '\\'
            """)
    List<UUID> search(String pattern);

    @Query(PROFILE + "WHERE u.tumId = :tumId")
    Optional<Profile> findProfileByTumId(String tumId);

    @Query(PROFILE + "WHERE u.oidcIssuer = :issuer AND u.oidcSubject = :subject AND u.tumId = :tumId")
    Optional<Profile> findProfileByIdentity(String issuer, String subject, String tumId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserAccount> findLockedById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserAccount> findLockedByTumId(String tumId);

    List<Contact> findByLastPlatformAdminTrueAndEmailNotNullAndLastSignInAtAfter(Instant after);

    List<Contact> findByIdInAndEmailNotNull(Collection<UUID> ids);

    List<MemberProfile> findByIdIn(Collection<UUID> ids);

    @Query("SELECT u.id FROM UserAccount u WHERE u.lastSignInAt IS NULL OR u.lastSignInAt < :before ORDER BY u.id")
    List<UUID> findIdsNotSignedInSince(Instant before);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM UserAccount u WHERE u.id = :id")
    int deleteAccount(UUID id);

    @Transactional
    @Modifying
    @Query("UPDATE UserAccount u SET u.lastPlatformAdmin = false WHERE u.id = :id AND u.lastPlatformAdmin = true")
    int clearAdminContact(UUID id);

    // Native: ON CONFLICT on the unique tum_id lets concurrent appointments of one person share a placeholder.
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO user_account(id, tum_id) VALUES (:id, :tumId) ON CONFLICT (tum_id) DO NOTHING
            """)
    int insertPlaceholder(UUID id, String tumId);

    /** Returns 0 if the TUM ID or the OIDC identity already has an account. */
    // Native: ON CONFLICT on the unique tum_id and OIDC identity lets concurrent first sign-ins meet on one row.
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO user_account(id, tum_id, oidc_issuer, oidc_subject) VALUES (:id, :tumId, :issuer, :subject)
            ON CONFLICT DO NOTHING
            """)
    int insertSignedIn(UUID id, String tumId, String issuer, String subject);

    record Profile(UUID id, String tumId, String name, String email, Instant lastSignInAt, Instant pictureConfirmedAt,
            Instant offboardedAt, Long githubId, String login, Instant linkedAt) {

        Account account() {
            var github = githubId == null ? null
                    : new LinkedGitHubAccount(Long.toString(githubId), login,
                            URI.create("https://avatars.githubusercontent.com/u/" + githubId), linkedAt);
            return new Account(id, tumId, name, email, lastSignInAt, pictureConfirmedAt, offboardedAt, github);
        }
    }
}
