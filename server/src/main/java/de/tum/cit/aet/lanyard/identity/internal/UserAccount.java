package de.tum.cit.aet.lanyard.identity.internal;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;

/** Inserted by {@link UserAccountRepository}. Updates write only the changed columns. */
@Entity
@DynamicUpdate
@Table(name = "user_account")
class UserAccount {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String tumId;

    private String name;

    private String email;

    private Instant lastSignInAt;

    private boolean lastPlatformAdmin;

    private Instant pictureConfirmedAt;

    private Instant offboardedAt;

    private String oidcIssuer;

    private String oidcSubject;

    protected UserAccount() {
    }

    UUID id() {
        return id;
    }

    /** A placeholder that nobody has signed in to yet. */
    boolean unclaimed() {
        return oidcSubject == null && lastSignInAt == null;
    }

    boolean boundTo(String issuer, String subject) {
        return issuer.equals(oidcIssuer) && subject.equals(oidcSubject);
    }

    void signIn(String issuer, String subject, String name, String email, Instant at, boolean platformAdmin) {
        this.oidcIssuer = issuer;
        this.oidcSubject = subject;
        this.name = name;
        this.email = email;
        this.lastSignInAt = at;
        this.lastPlatformAdmin = platformAdmin;
    }

    void offboard(Instant at) {
        this.offboardedAt = at;
    }

    /** The confirmation was for the picture of the unlinked GitHub account (spec 018). */
    void resetPicture() {
        this.pictureConfirmedAt = null;
    }

    void confirmPicture(Instant at) {
        this.pictureConfirmedAt = at;
    }
}
