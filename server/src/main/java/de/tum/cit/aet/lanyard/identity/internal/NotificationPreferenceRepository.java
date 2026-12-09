package de.tum.cit.aet.lanyard.identity.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.tum.cit.aet.lanyard.identity.UserDirectory.NotificationKind;

interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, NotificationPreference.Key> {

    List<NotificationPreference> findByUserId(UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM NotificationPreference p WHERE p.userId = :userId")
    int deleteByUserId(UUID userId);

    List<NotificationPreference> findByUserIdInAndKindAndEnabledFalse(Collection<UUID> userIds, NotificationKind kind);
}
