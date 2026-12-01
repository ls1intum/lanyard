package de.tum.cit.aet.lanyard.enforcement.internal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An alert for platform admins, sent once. The key identifies the alert so it is only stored once. */
@Entity
@Table(name = "admin_alert")
class AdminAlert {

    @Id
    private String key;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false)
    private String body;

    private Instant sentAt;

    protected AdminAlert() {
    }

    AdminAlert(String key, String subject, String body) {
        this.key = key;
        this.subject = subject;
        this.body = body;
    }

    String subject() {
        return subject;
    }

    String body() {
        return body;
    }

    void sent(Instant at) {
        sentAt = at;
    }
}
