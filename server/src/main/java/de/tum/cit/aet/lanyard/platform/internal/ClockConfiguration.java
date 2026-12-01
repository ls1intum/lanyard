package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
class ClockConfiguration {

    @Bean
    @Profile("!e2e")
    Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    @Profile("e2e")
    MutableClock mutableClock() {
        return new MutableClock(new AtomicReference<>(), ZoneOffset.UTC);
    }

    static class MutableClock extends Clock {

        private final Clock system = Clock.systemUTC();

        private final AtomicReference<Instant> time;

        private final ZoneId zone;

        MutableClock(AtomicReference<Instant> time, ZoneId zone) {
            this.time = time;
            this.zone = zone;
        }

        void set(Instant instant) {
            time.set(instant);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(time, zone);
        }

        @Override
        public Instant instant() {
            Instant fixed = time.get();
            return fixed == null ? system.instant() : fixed;
        }
    }
}
