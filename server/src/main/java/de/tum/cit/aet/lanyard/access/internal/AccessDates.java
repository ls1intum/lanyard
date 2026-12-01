package de.tum.cit.aet.lanyard.access.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;

import de.tum.cit.aet.lanyard.platform.DomainProblem;

final class AccessDates {

    static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private AccessDates() {
    }

    static Instant appointmentEnd(LocalDate requested, Clock clock, Period maximum) {
        LocalDate today = LocalDate.now(clock.withZone(BERLIN));
        if (requested == null || !requested.isAfter(today) || requested.isAfter(today.plus(maximum))) {
            throw DomainProblem.invalid("end_date_out_of_range");
        }
        return endOf(requested);
    }

    static Instant endOf(LocalDate day) {
        return day.plusDays(1).atStartOfDay(BERLIN).toInstant();
    }

    static LocalDate lastDay(Instant end) {
        return end.atZone(BERLIN).toLocalDate().minusDays(1);
    }
}
