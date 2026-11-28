package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Instant;
import java.time.Duration;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@Profile("e2e")
@RestController
class TestClockController {
    private final ClockConfiguration.MutableClock clock;

    TestClockController(ClockConfiguration.MutableClock clock) {
        this.clock = clock;
    }

    @PostMapping("/test/clock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void set(@RequestBody ClockTime body) {
        if (body.shift() != null && body.set() == null) {
            clock.set(clock.instant().plus(body.shift()));
        } else if (body.set() != null && body.shift() == null) {
            clock.set(body.set());
        } else {
            throw DomainProblem.invalid("invalid_clock_change");
        }
    }

    record ClockTime(Instant set, Duration shift) {}
}
