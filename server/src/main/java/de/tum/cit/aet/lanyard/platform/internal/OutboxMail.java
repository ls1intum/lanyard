package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "mail_outbox")
class OutboxMail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String recipientName;

    @Column(nullable = false)
    private String recipientEmail;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false)
    private String body;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    @Column(nullable = false)
    private int attempts;

    private Instant sentAt;

    private Instant droppedAt;

    private String lastError;

    protected OutboxMail() {
    }

    OutboxMail(String recipientName, String recipientEmail, String subject, String body, Instant at) {
        this.recipientName = recipientName;
        this.recipientEmail = recipientEmail;
        this.subject = subject;
        this.body = body;
        this.createdAt = at;
        this.nextAttemptAt = at;
    }

    String recipientName() {
        return recipientName;
    }

    String recipientEmail() {
        return recipientEmail;
    }

    String subject() {
        return subject;
    }

    String body() {
        return body;
    }

    Instant createdAt() {
        return createdAt;
    }

    int attempts() {
        return attempts;
    }

    void sent(Instant at) {
        this.sentAt = at;
    }

    void failed(Instant retryAt, String error) {
        this.attempts++;
        this.nextAttemptAt = retryAt;
        this.lastError = error;
    }

    void drop(Instant at) {
        this.droppedAt = at;
    }
}
