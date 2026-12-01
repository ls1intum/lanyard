package de.tum.cit.aet.lanyard.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class FlowCookieTest {

    private static final String SECRET = "a-local-test-key-with-more-than-thirty-two-bytes";

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-28T11:00:00Z"), ZoneOffset.UTC);

    @Test
    void bindsPurposeStateAndExpiry() {
        var codec = new FlowCookie(JsonMapper.shared(), CLOCK, SECRET);
        var flow = codec.create("github", "one-user", "/setup");
        var cookie = codec.encode(flow);
        assertThat(codec.decode(cookie, "github", flow.state())).isEqualTo(flow);
        assertThat(codec.decode(cookie, "login", flow.state())).isNull();
        assertThat(codec.decode(cookie, "github", "wrong")).isNull();
        assertThat(codec.decode(cookie + "x", "github", flow.state())).isNull();
        assertThat(new FlowCookie(JsonMapper.shared(), Clock.offset(CLOCK, FlowCookie.LIFE), SECRET).decode(cookie,
                "github", flow.state())).isNull();
        assertThat(FlowCookie.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
                .isEqualTo("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
    }

    @Test
    void acceptsOnlyLocalPaths() {
        assertThat(FlowCookie.safePath("/manage?tab=orgs#heading")).isEqualTo("/manage?tab=orgs#heading");
        assertThat(FlowCookie.safePath(null)).isNull();
        List.of("//example.test", "/%2Fexample.test", "/%5cexample.test", "https://example.test/", "text", "/%00")
                .forEach(path -> assertThat(FlowCookie.safePath(path)).isEqualTo("/"));
    }
}
