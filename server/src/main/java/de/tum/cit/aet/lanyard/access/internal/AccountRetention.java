package de.tum.cit.aet.lanyard.access.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

/**
 * Deletes accounts that have been inactive for a year (spec 019 FR-002 to FR-004): no sign-in for a year, no open
 * access, and the last membership ended and the last grant was decided more than a year ago. The account goes with its
 * GitHub link, email settings, grants, memberships, provisioning tasks and the audit events about the person.
 */
@Component
class AccountRetention {

    private static final System.Logger LOG = System.getLogger(AccountRetention.class.getName());

    /** Years of inactivity after which an account is deleted (spec 019 FR-002). */
    static final int INACTIVE_YEARS = 1;

    private final UserDirectory users;

    private final MembershipStore members;

    private final GrantStore grants;

    private final ProvisioningCommands provisioning;

    private final AuditLog audit;

    private final Clock clock;

    private final TransactionTemplate transactions;

    AccountRetention(UserDirectory users, MembershipStore members, GrantStore grants, ProvisioningCommands provisioning,
            AuditLog audit, Clock clock, PlatformTransactionManager transactionManager) {
        this.users = users;
        this.members = members;
        this.grants = grants;
        this.provisioning = provisioning;
        this.audit = audit;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** Deletes every inactive account, each in its own transaction; returns how many were deleted. */
    int run() {
        Instant cutoff = clock.instant().atZone(ZoneOffset.UTC).minusYears(INACTIVE_YEARS).toInstant();
        int deleted = 0;
        for (UUID candidate : users.notSignedInSince(cutoff)) {
            try {
                if (Boolean.TRUE.equals(transactions.execute(status -> deleteIfInactive(candidate, cutoff)))) {
                    deleted++;
                }
            }
            catch (RuntimeException error) {
                // Logs no personal data (spec 002 NFR Privacy); the next run tries again.
                LOG.log(System.Logger.Level.WARNING, "Could not delete inactive account {0}: {1}", candidate,
                        error.getClass().getSimpleName());
            }
        }
        if (deleted > 0) {
            LOG.log(System.Logger.Level.INFO, "Deleted {0} inactive accounts", deleted);
        }
        return deleted;
    }

    /** Checks again under the account lock, so a sign-in, request or grant in the meantime keeps the account. */
    private boolean deleteIfInactive(UUID id, Instant cutoff) {
        users.lock(id);
        var account = users.get(id);
        if (account.lastSignInAt() != null && !account.lastSignInAt().isBefore(cutoff)) {
            return false;
        }
        if (!members.openForUser(id).isEmpty() || !grants.open(id).isEmpty()) {
            return false;
        }
        var memberships = members.forUser(id);
        var history = grants.ofUser(id);
        boolean recent = Stream
                .concat(memberships.stream().flatMap(member -> Stream.of(member.startsAt(), member.endedAt())),
                        history.stream().flatMap(grant -> Stream.of(grant.requestedAt(), grant.decidedAt())))
                .filter(Objects::nonNull).anyMatch(at -> !at.isBefore(cutoff));
        if (recent) {
            return false;
        }
        List<UUID> membershipIds = memberships.stream().map(MembershipStore.Member::id).toList();
        if (provisioning.hasOpenTasks(membershipIds)) {
            return false;
        }
        provisioning.deleteTasks(membershipIds);
        grants.unlinkUser(id);
        members.deleteUser(id);
        grants.deleteUser(id);
        users.delete(id);
        audit.erase(id);
        return true;
    }
}
