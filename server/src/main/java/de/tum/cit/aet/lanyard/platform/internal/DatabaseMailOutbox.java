package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.platform.MailOutbox;
import de.tum.cit.aet.lanyard.platform.Notifier;

@Service
class DatabaseMailOutbox implements MailOutbox {

    private static final System.Logger LOG = System.getLogger(DatabaseMailOutbox.class.getName());

    /** A mail that could not be sent for this long is dropped (spec 016 edge cases). */
    private static final Duration GIVE_UP = Duration.ofHours(24);

    /** Mails are kept this long after they were queued (spec 019 FR-001). */
    static final Duration RETENTION = Duration.ofDays(30);

    private final OutboxMailRepository mails;

    private final Notifier notifier;

    private final Clock clock;

    DatabaseMailOutbox(OutboxMailRepository mails, Notifier notifier, Clock clock) {
        this.mails = mails;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Override
    public void queue(Notifier.Message message) {
        Instant now = clock.instant();
        for (var recipient : message.recipients()) {
            if (recipient.email() != null && !recipient.email().isBlank()) {
                mails.save(new OutboxMail(recipient.name(), recipient.email(), message.subject(), message.body(), now));
            }
        }
    }

    @Override
    @Transactional
    public int deliverDue() {
        Instant now = clock.instant();
        int sent = 0;
        for (OutboxMail mail : mails.findDue(now, Limit.of(200))) {
            try {
                notifier.send(new Notifier.Message(
                        List.of(new Notifier.Recipient(mail.recipientName(), mail.recipientEmail())), mail.subject(),
                        mail.body()));
                mail.sent(now);
                sent++;
            }
            catch (RuntimeException error) {
                if (!now.isBefore(mail.createdAt().plus(GIVE_UP))) {
                    mail.drop(now);
                    LOG.log(System.Logger.Level.WARNING, "Dropped a mail after 24 hours: {0}",
                            error.getClass().getSimpleName());
                }
                else {
                    mail.failed(now.plus(Duration.ofMinutes(Math.min(60, 1L << Math.min(6, mail.attempts())))),
                            error.getClass().getSimpleName());
                }
            }
        }
        return sent;
    }

    @Override
    @Transactional
    public int purge() {
        return mails.deleteFinishedBefore(clock.instant().minus(RETENTION));
    }
}
