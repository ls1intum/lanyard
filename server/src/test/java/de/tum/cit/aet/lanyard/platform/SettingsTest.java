package de.tum.cit.aet.lanyard.platform;

import java.net.URI;
import java.time.Period;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SettingsTest {
    @Test
    void validatesSettingsAndCopiesLists() {
        var presets = new ArrayList<>(List.of(Period.ofMonths(1)));
        var access = new Settings.Access(presets, Period.ofMonths(12), Period.ofMonths(12), null,
                Period.ofDays(3), Period.ofDays(30), URI.create("https://example.test/conduct"), null);
        presets.clear();
        assertThat(access.durationPresets()).containsExactly(Period.ofMonths(1));
        assertThat(access.reminderOffsets()).isEmpty();
        assertThatThrownBy(() -> new Settings.Access(null, Period.ofMonths(13), Period.ofMonths(12), null,
                Period.ofDays(3), Period.ofDays(30), URI.create("https://example.test"), null))
                .hasMessageContaining("max-duration");
        assertThatThrownBy(() -> new Settings.Access(null, Period.ofMonths(12), Period.ofMonths(12), null,
                Period.ofDays(3), Period.ofDays(30), URI.create("http://example.test"), null))
                .hasMessageContaining("conduct-source-url");
        assertThatThrownBy(() -> new Settings.Retention(Period.ZERO, Period.ofYears(1), Period.ofYears(2)))
                .hasMessageContaining("audit-retention");
    }
}
