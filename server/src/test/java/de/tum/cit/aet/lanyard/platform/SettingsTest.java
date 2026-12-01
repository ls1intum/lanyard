package de.tum.cit.aet.lanyard.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SettingsTest {

    @Test
    void requiresALoopbackPublicAddressForTheEndToEndProfile() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("e2e");
        var local = new PublicAddress(URI.create("http://localhost:3000"), environment);
        assertThat(local.path("/login")).isEqualTo(URI.create("http://localhost:3000/login"));
        assertThatThrownBy(() -> new PublicAddress(URI.create("https://lanyard.example.test"), environment))
                .hasMessageContaining("requires a loopback");
    }

    @Test
    void validatesSettingsAndCopiesLists() {
        var presets = new ArrayList<>(List.of(Period.ofMonths(1)));
        var access = new Settings.Access(presets, Period.ofMonths(12), Period.ofMonths(12), null, Period.ofDays(3),
                Period.ofDays(30), URI.create("https://example.test/conduct"), null);
        presets.clear();
        assertThat(access.durationPresets()).containsExactly(Period.ofMonths(1));
        assertThat(access.reminderOffsets()).isEmpty();
        assertThatThrownBy(() -> new Settings.Access(null, Period.ofMonths(13), Period.ofMonths(12), null,
                Period.ofDays(3), Period.ofDays(30), URI.create("https://example.test"), null))
                .hasMessageContaining("max-duration");
        assertThatThrownBy(() -> new Settings.Access(null, Period.ofMonths(12), Period.ofMonths(12), null,
                Period.ofDays(3), Period.ofDays(30), URI.create("http://example.test"), null))
                .hasMessageContaining("conduct-source-url");
    }
}
