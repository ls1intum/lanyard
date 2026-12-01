package de.tum.cit.aet.lanyard.platform;

import java.util.List;

/** Sends mails, such as error reports to platform admins. */
public interface Notifier {

    void send(Message message);

    record Recipient(String name, String email) {
    }

    record Message(List<Recipient> recipients, String subject, String body) {
    }
}
