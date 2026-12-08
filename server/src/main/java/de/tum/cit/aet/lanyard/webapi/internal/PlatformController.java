package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.Notifier;
import de.tum.cit.aet.lanyard.platform.PublicAddress;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Checks for platform admins that the service is set up correctly. */
@RestController
@Tag(name = "Platform")
class PlatformController {

    private static final System.Logger LOG = System.getLogger(PlatformController.class.getName());

    private final PermissionCheck permissions;

    private final UserDirectory users;

    private final Notifier mail;

    private final AuditLog audit;

    private final PublicAddress address;

    private final Clock clock;

    PlatformController(PermissionCheck permissions, UserDirectory users, Notifier mail, AuditLog audit,
            PublicAddress address, Clock clock) {
        this.permissions = permissions;
        this.users = users;
        this.mail = mail;
        this.audit = audit;
        this.address = address;
        this.clock = clock;
    }

    /**
     * Sends a test mail to the calling platform admin through the configured relay, at once rather than through the
     * alert queue, so that a relay error shows on the page.
     */
    @PostMapping("/api/platform/test-mail")
    TestMail sendTestMail(@AuthenticationPrincipal Caller caller) {
        permissions.requirePlatformAdmin(caller);
        var account = users.get(caller.userId());
        if (account.email() == null || account.email().isBlank()) {
            throw DomainProblem.conflict("no_email");
        }
        Instant now = clock.instant();
        try {
            mail.send(
                    new Notifier.Message(List.of(new Notifier.Recipient(account.name(), account.email())), "Test mail",
                            "This is a test mail from Lanyard, sent at " + now + " to check the mail relay.\n"
                                    + "Failure reports and admin alerts use the same relay and sender.\n\n"
                                    + address.path("/manage/platform/orgs")));
        }
        catch (RuntimeException error) {
            LOG.log(System.Logger.Level.WARNING, "Test mail failed: {0}", error.getClass().getSimpleName());
            var problem = new DomainProblem(503, "mail_unavailable",
                    "The mail relay did not accept the mail. The application server log names the reason.");
            problem.initCause(error);
            throw problem;
        }
        audit.append(new AuditLog.Event(caller.userId(), caller.userId(), "TEST_MAIL_SENT", null, null, null, null,
                null, account.email()));
        return new TestMail(account.email(), now);
    }

    record TestMail(String sentTo, Instant sentAt) {
    }
}
