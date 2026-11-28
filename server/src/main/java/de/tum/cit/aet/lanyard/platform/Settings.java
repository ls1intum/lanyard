package de.tum.cit.aet.lanyard.platform;

import java.net.URI;
import java.time.Period;
import java.util.List;

public interface Settings {
    Access access();
    Retention retention();

    record Access(List<Period> durationPresets, Period maxDuration, Period maxAppointment,
                  List<Period> reminderOffsets, Period invitationTimeout, Period acceptanceTimeout,
                  URI conductSourceUrl, URI guidelinesSourceUrl) {
        public Access {
            durationPresets = List.copyOf(durationPresets == null ? List.of() : durationPresets);
            reminderOffsets = List.copyOf(reminderOffsets == null ? List.of() : reminderOffsets);
            durationPresets.forEach(period -> positive("duration-presets", period));
            reminderOffsets.forEach(period -> positive("reminder-offsets", period));
            capped("max-duration", maxDuration);
            capped("max-appointment", maxAppointment);
            positive("invitation-timeout", invitationTimeout);
            positive("acceptance-timeout", acceptanceTimeout);
            https("conduct-source-url", conductSourceUrl);
            if (guidelinesSourceUrl != null) {
                https("guidelines-source-url", guidelinesSourceUrl);
            }
        }
    }

    record Retention(Period auditRetention, Period requestDetailsRetention, Period idleAccountDeletion) {
        public Retention {
            positive("audit-retention", auditRetention);
            positive("request-details-retention", requestDetailsRetention);
            positive("idle-account-deletion", idleAccountDeletion);
        }
    }

    private static void positive(String key, Period period) {
        if (period == null || period.isZero() || period.isNegative()) {
            throw new IllegalArgumentException("lanyard setting " + key + " must be a positive period");
        }
    }

    private static void capped(String key, Period period) {
        positive(key, period);
        var anchor = java.time.LocalDate.of(2000, 1, 1);
        if (anchor.plus(period).isAfter(anchor.plusMonths(12))) {
            throw new IllegalArgumentException("lanyard setting " + key + " must be at most 12 months");
        }
    }

    private static void https(String key, URI uri) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("lanyard setting " + key + " must be an HTTPS URL");
        }
    }
}
