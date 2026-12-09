package de.tum.cit.aet.lanyard.platform;

/**
 * Queues mails in the caller's transaction; a job sends them through {@link Notifier} (spec 016 FR-001), so a relay
 * outage delays mail and loses none.
 */
public interface MailOutbox {

    void queue(Notifier.Message message);

    /** Sends the due mails; returns how many were sent. */
    int deliverDue();

    /** Deletes sent and dropped mails 30 days after they were queued (spec 019 FR-001); returns how many. */
    int purge();
}
