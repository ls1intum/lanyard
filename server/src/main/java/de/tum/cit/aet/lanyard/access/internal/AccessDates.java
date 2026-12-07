package de.tum.cit.aet.lanyard.access.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.List;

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

    static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(BERLIN));
    }

    static LocalDate day(Instant instant) {
        return instant.atZone(BERLIN).toLocalDate();
    }

    /** The latest end that a request or extension made on this day may get: the end of the day + {@code max}. */
    static Instant cap(LocalDate requestDay, Period max) {
        return endOf(requestDay.plus(max));
    }

    /** A preset must be one of the configured ones (spec 008 FR-002). */
    static Period preset(Period duration, List<Period> presets) {
        if (!presets.contains(duration)) {
            throw DomainProblem.invalid("unknown_duration");
        }
        return duration;
    }

    /**
     * A custom end date: after the request day and at most {@code max} after it; it ends with that day in
     * Europe/Berlin (spec 008 FR-003).
     */
    static Instant customEnd(LocalDate endDate, LocalDate requestDay, Period max) {
        if (!endDate.isAfter(requestDay) || endDate.isAfter(requestDay.plus(max))) {
            throw DomainProblem.invalid("end_date_out_of_range");
        }
        return endOf(endDate);
    }

    /**
     * The end of an extension: the current end + the preset, in Berlin calendar time like an activation, or the end
     * of the new date. It must lie after the current end and within the cap of the extension request day (FR-007).
     */
    static Instant extensionEnd(Instant current, Period duration, LocalDate endDate, LocalDate requestDay, Period max) {
        Instant end = duration != null ? current.atZone(BERLIN).plus(duration).toInstant() : endOf(endDate);
        if (!end.isAfter(current) || end.isAfter(cap(requestDay, max))) {
            throw DomainProblem.invalid("end_date_out_of_range");
        }
        return end;
    }

    static Instant endOf(LocalDate day) {
        return day.plusDays(1).atStartOfDay(BERLIN).toInstant();
    }

    static LocalDate lastDay(Instant end) {
        return end.atZone(BERLIN).toLocalDate().minusDays(1);
    }
}
