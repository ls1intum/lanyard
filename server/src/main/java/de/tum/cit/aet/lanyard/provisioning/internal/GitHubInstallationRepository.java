package de.tum.cit.aet.lanyard.provisioning.internal;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface GitHubInstallationRepository extends JpaRepository<GitHubInstallation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GitHubInstallation> findLockedById(long id);

    Optional<GitHubInstallation> findByGithubOrgIdAndPausedFalse(long githubOrgId);

    boolean existsByIdAndGithubOrgIdAndPausedFalse(long id, long githubOrgId);

    @Transactional
    @Modifying
    @Query("""
            UPDATE GitHubInstallation i SET i.paused = true
            WHERE i.githubOrgId = :githubOrgId AND i.id <> :id AND i.paused = false
            """)
    int pauseOthers(long githubOrgId, long id);

    @Transactional
    @Modifying
    @Query("UPDATE GitHubInstallation i SET i.login = :login WHERE i.githubOrgId = :githubOrgId")
    int rename(long githubOrgId, String login);
}
