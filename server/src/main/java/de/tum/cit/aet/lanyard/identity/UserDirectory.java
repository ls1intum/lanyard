package de.tum.cit.aet.lanyard.identity;

import java.net.URI;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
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

    record Account(UUID id, String tumId, String name, String email, Instant lastSignInAt, Instant pictureConfirmedAt,
            LinkedGitHubAccount github) {
    }

    record Contact(UUID id, String name, String email) {
    }

    record MemberProfile(UUID id, String tumId, String name, String email) {
    }

    record LinkedGitHubAccount(String id, String login, URI avatarUrl, Instant linkedAt) {
    }
}
