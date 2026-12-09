package de.tum.cit.aet.lanyard.identity;

import java.net.URI;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Users by TUM ID with their contact details and linked GitHub account. */
public interface UserDirectory {

    Account get(UUID id);

    Account findOrCreatePlaceholder(String tumId);

    void lock(UUID id);

    Account confirmPicture(UUID id);

    List<Contact> platformAdminContacts();

    List<Contact> contacts(Collection<UUID> ids);

    List<MemberProfile> memberProfiles(Collection<UUID> ids);

    /** The users linked to these numeric GitHub user IDs; IDs without a linked user are left out. */
    List<Account> byGitHubIds(Collection<Long> githubIds);

    List<Account> accounts(Collection<UUID> ids);

    /** Records an offboarding (spec 012); the caller ends the access in the same transaction. */
    void markOffboarded(UUID id);

    /**
     * Removes the person's GitHub link and picture confirmation, so their next sign-in links an account again (ACC-3,
     * spec 018). The caller checks that no access is open; returns the removed link.
     */
    LinkedGitHubAccount unlinkGitHub(UUID id);

    /** Accounts without a sign-in at or after {@code before}, placeholders included (spec 019). */
    List<UUID> notSignedInSince(Instant before);

    /**
     * Deletes the account with its GitHub link and email settings (spec 019 FR-003). The caller locks the account and
     * deletes everything else that refers to it in the same transaction.
     */
    void delete(UUID id);

    /** The people among {@code ids} with an email address who have not switched this kind off. */
    List<Contact> recipients(Collection<UUID> ids, NotificationKind kind);

    Map<NotificationKind, Boolean> emailSettings(UUID user);

    Map<NotificationKind, Boolean> setEmailSettings(UUID user, Map<NotificationKind, Boolean> settings);

    /** Users whose TUM ID, name or GitHub login contains the text, ignoring case (spec 009 OVW-2). */
    List<UUID> search(String text);

    /** {@code offboardedAt} is the last offboarding; the person counts as offboarded until a later sign-in (DD-40). */
    record Account(UUID id, String tumId, String name, String email, Instant lastSignInAt, Instant pictureConfirmedAt,
            Instant offboardedAt, LinkedGitHubAccount github) {

        public boolean offboarded() {
            return offboardedAt != null && (lastSignInAt == null || !lastSignInAt.isAfter(offboardedAt));
        }
    }

    /** The kinds of mail a person can switch off; {@code ERROR} is always sent (REQ-10, DD-39). */
    enum NotificationKind {
        NEW_REQUEST, REQUEST_DECIDED, ACCESS_ENDING, EXPIRING_MEMBERS_DIGEST, APPOINTMENT_ENDING, INVITATION_PENDING,
        NO_MAINTAINER, ERROR
    }

    record Contact(UUID id, String name, String email) {
    }

    record MemberProfile(UUID id, String tumId, String name, String email) {
    }

    record LinkedGitHubAccount(String id, String login, URI avatarUrl, Instant linkedAt) {
    }
}
