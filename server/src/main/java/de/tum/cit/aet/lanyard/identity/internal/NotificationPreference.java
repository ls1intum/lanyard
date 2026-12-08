package de.tum.cit.aet.lanyard.identity.internal;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import de.tum.cit.aet.lanyard.identity.UserDirectory.NotificationKind;

/** A person's choice for one kind of mail; a missing row means on (DD-39). */
@Entity
@IdClass(NotificationPreference.Key.class)
@Table(name = "notification_preference")
class NotificationPreference {

    record Key(UUID userId, NotificationKind kind) implements Serializable {
    }

    @Id
    private UUID userId;

    @Id
    @Enumerated(EnumType.STRING)
    private NotificationKind kind;

    @Column(nullable = false)
    private boolean enabled;

    protected NotificationPreference() {
    }

    NotificationPreference(UUID userId, NotificationKind kind, boolean enabled) {
        this.userId = userId;
        this.kind = kind;
        this.enabled = enabled;
    }

    UUID userId() {
        return userId;
    }

    NotificationKind kind() {
        return kind;
    }

    boolean enabled() {
        return enabled;
    }

    void enabled(boolean value) {
        this.enabled = value;
    }
}
