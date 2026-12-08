package de.tum.cit.aet.lanyard.access.internal;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** A reminder already sent for a membership, so that each is sent once (spec 016 FR-003). */
@Entity
@IdClass(MembershipReminder.Key.class)
@Table(name = "membership_reminder")
class MembershipReminder {

    record Key(UUID membershipId, String reminder) implements Serializable {
    }

    @Id
    private UUID membershipId;

    @Id
    private String reminder;

    @Column(nullable = false)
    private Instant sentAt;

    protected MembershipReminder() {
    }

    MembershipReminder(UUID membershipId, String reminder, Instant sentAt) {
        this.membershipId = membershipId;
        this.reminder = reminder;
        this.sentAt = sentAt;
    }
}
