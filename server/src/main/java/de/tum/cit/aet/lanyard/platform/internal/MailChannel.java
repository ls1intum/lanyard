package de.tum.cit.aet.lanyard.platform.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.platform.Notifier;

@Component
class MailChannel implements Notifier {

    private final JavaMailSender relay;

    private final String sender;

    MailChannel(JavaMailSender relay, @Value("${lanyard.mail.from}") String sender) {
        if (sender.isBlank() || !sender.contains("@") || sender.contains("\n") || sender.contains("\r")) {
            throw new IllegalArgumentException("lanyard.mail.from must contain the sender's email address");
        }
        this.relay = relay;
        this.sender = sender;
    }

    @Override
    public void send(Message message) {
        for (Recipient recipient : message.recipients()) {
            var mail = new SimpleMailMessage();
            mail.setFrom(sender);
            mail.setTo(recipient.email());
            mail.setSubject("[Lanyard] " + message.subject());
            mail.setText(message.body());
            relay.send(mail);
        }
    }
}
