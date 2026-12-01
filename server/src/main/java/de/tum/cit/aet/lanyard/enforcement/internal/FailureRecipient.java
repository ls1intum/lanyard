package de.tum.cit.aet.lanyard.enforcement.internal;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/** A recipient who received the report about one failure of a task, identified by its failure time. */
@Entity
@Immutable
@Table(name = "failure_recipient")
class FailureRecipient {

    @Embeddable
    record Key(UUID taskId, Instant failedAt, String recipient) implements Serializable {
    }

    @EmbeddedId
    private Key id;

    protected FailureRecipient() {
    }

    FailureRecipient(UUID taskId, Instant failedAt, String recipient) {
        this.id = new Key(taskId, failedAt, recipient);
    }

    String recipient() {
        return id.recipient();
    }
}
