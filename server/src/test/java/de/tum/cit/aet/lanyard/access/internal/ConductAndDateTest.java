package de.tum.cit.aet.lanyard.access.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

class ConductAndDateTest {

    @Test
    void sanitizesUntrustedHtmlAndResolvesRelativeLinks() {
        String html = ConductFetcher.sanitize("""
                <main><h1>Conduct</h1><p>Be kind.</p><a href="/more">Read</a>
                <a href="javascript:alert(1)">Unsafe</a><p style="color:red" onclick="x()">Text</p>
                <script>bad()</script><iframe src="https://bad.test"></iframe><svg><text>Hidden</text></svg></main>
                """, URI.create("https://example.test/conduct"), "text/html");
        assertThat(html).contains("<h2>Conduct</h2>", "<p>Be kind.</p>", "https://example.test/more")
                .doesNotContain("javascript:", "iframe", "script", "onclick", "style=", "svg", "Hidden");
        assertThat(ConductFetcher.sanitize("## Conduct\n\n- Be kind.", URI.create("https://example.test"),
                "text/markdown")).contains("<h2>Conduct</h2>", "<li>Be kind.</li>");
        assertThat(ConductFetcher.sanitize("# Conduct\n\n## Pledge\n\nWe pledge.\n\n* Be kind.\n* Be fair.",
                URI.create("https://raw.example.test/CODE_OF_CONDUCT.md"), "text/plain; charset=utf-8"))
                .contains("<h2>Conduct</h2>", "<h2>Pledge</h2>", "<p>We pledge.</p>", "<li>Be kind.</li>")
                .doesNotContain("#");
        assertThat(ConductService.sha256("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThatThrownBy(() -> new ConductFetcher().fetch(URI.create("http://localhost/conduct")))
                .hasMessageContaining("HTTPS");
    }

    @Test
    void acceptsOnlySameOriginConductRedirects() throws Exception {
        URI source = URI.create("https://conduct.example.test/policy/start");
        assertThat(ConductFetcher.redirect(source, source, "next")).isEqualTo(source.resolve("next"));
        assertThatThrownBy(() -> ConductFetcher.redirect(source, source, "https://other.example.test/policy"))
                .hasMessageContaining("configured HTTPS origin");
        assertThatThrownBy(() -> ConductFetcher.redirect(source, source, "https://conduct.example.test:8443/policy"))
                .hasMessageContaining("configured HTTPS origin");
    }

    @Test
    void appointmentRemainsValidThroughLastBerlinDay() {
        var clock = Clock.fixed(Instant.parse("2026-03-26T23:30:00Z"), ZoneOffset.UTC);
        assertThat(AccessDates.appointmentEnd(LocalDate.parse("2026-03-29"), clock, Period.ofMonths(12)))
                .isEqualTo(Instant.parse("2026-03-29T22:00:00Z"));
        assertThat(AccessDates.lastDay(Instant.parse("2026-03-29T22:00:00Z"))).isEqualTo(LocalDate.parse("2026-03-29"));
        assertThatThrownBy(() -> AccessDates.appointmentEnd(LocalDate.parse("2026-03-27"), clock, Period.ofMonths(12)))
                .hasFieldOrPropertyWithValue("code", "end_date_out_of_range");
        assertThatThrownBy(() -> AccessDates.appointmentEnd(LocalDate.parse("2027-03-28"), clock, Period.ofMonths(12)))
                .hasFieldOrPropertyWithValue("code", "end_date_out_of_range");
    }

    @Test
    void customEndsPresetsAndExtensionsStayWithinTheCapSpec008() {
        var max = Period.ofMonths(12);
        var day = LocalDate.parse("2027-01-31");
        // Leap year and the daylight-saving change: 2028-02-29 ends at 23:00 UTC, 2027-03-28 at 22:00 UTC.
        assertThat(AccessDates.customEnd(LocalDate.parse("2027-03-28"), day, max))
                .isEqualTo(Instant.parse("2027-03-28T22:00:00Z"));
        assertThat(AccessDates.customEnd(LocalDate.parse("2028-01-31"), day, max))
                .isEqualTo(Instant.parse("2028-01-31T23:00:00Z"));
        assertThatThrownBy(() -> AccessDates.customEnd(LocalDate.parse("2028-02-01"), day, max))
                .hasFieldOrPropertyWithValue("code", "end_date_out_of_range");
        assertThatThrownBy(() -> AccessDates.customEnd(day, day, max)).hasFieldOrPropertyWithValue("code",
                "end_date_out_of_range");
        assertThatThrownBy(() -> AccessDates.preset(Period.ofMonths(2), List.of(Period.ofMonths(1))))
                .hasFieldOrPropertyWithValue("code", "unknown_duration");
        // P1M from the end of 31 January ends with 28 February.
        Instant january = AccessDates.endOf(LocalDate.parse("2027-01-31"));
        assertThat(AccessDates.extensionEnd(january, Period.ofMonths(1), null, LocalDate.parse("2027-01-15"), max))
                .isEqualTo(Instant.parse("2027-02-28T23:00:00Z"));
        assertThat(AccessDates.extensionEnd(january, null, LocalDate.parse("2028-01-15"), LocalDate.parse("2027-01-15"),
                max)).isEqualTo(AccessDates.endOf(LocalDate.parse("2028-01-15")));
        assertThatThrownBy(
                () -> AccessDates.extensionEnd(january, Period.ofMonths(12), null, LocalDate.parse("2027-01-15"), max))
                .hasFieldOrPropertyWithValue("code", "end_date_out_of_range");
        assertThatThrownBy(() -> AccessDates.extensionEnd(january, null, LocalDate.parse("2027-01-20"),
                LocalDate.parse("2027-01-15"), max)).hasFieldOrPropertyWithValue("code", "end_date_out_of_range");
    }
}
