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

    /** The users linked to these numeric GitHub user IDs; IDs without a linked user are left out. */
    List<Account> byGitHubIds(Collection<Long> githubIds);

    List<Account> accounts(Collection<UUID> ids);

    /** Users whose TUM ID, name or GitHub login contains the text, ignoring case (spec 009 OVW-2). */
    List<UUID> search(String text);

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
