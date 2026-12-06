package de.tum.cit.aet.lanyard.access.internal;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

@Component
class ConductFetcher {

    private static final long MAX_BYTES = 1_048_576;

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final Safelist TAGS = Safelist.none()
            .addTags("p", "h2", "h3", "h4", "ul", "ol", "li", "a", "strong", "em", "b", "i", "code", "pre", "hr", "br",
                    "blockquote", "table", "caption", "thead", "tbody", "tr", "th", "td")
            .addAttributes("a", "href", "title").addProtocols("a", "href", "https", "http", "mailto")
            .addEnforcedAttribute("a", "rel", "noopener noreferrer");

    private final HttpClient http;

    ConductFetcher() {
        this(HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
    }

    ConductFetcher(HttpClient http) {
        this.http = http;
    }

    String fetch(URI source) throws IOException {
        URI target = source;
        requireHttps(source);
        for (int i = 0; i < 5; i++) {
            var request = HttpRequest.newBuilder(target).timeout(TIMEOUT).header("Accept", "text/html, text/markdown")
                    .build();
            var future = http.sendAsync(request,
                    HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(), MAX_BYTES));
            HttpResponse<String> response;
            try {
                response = future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            }
            catch (InterruptedException error) {
                future.cancel(true);
                Thread.currentThread().interrupt();
                throw new IOException("Conduct fetch interrupted");
            }
            catch (ExecutionException | TimeoutException error) {
                future.cancel(true);
                throw new IOException("Conduct source was unreachable or exceeded the time or size limit");
            }
            if (response.statusCode() >= 300 && response.statusCode() < 400) {
                String location = response.headers().firstValue("location")
                        .orElseThrow(() -> new IOException("Redirect has no location"));
                target = redirect(source, target, location);
                continue;
            }
            if (response.statusCode() != 200) {
                throw new IOException("Conduct source returned HTTP " + response.statusCode());
            }
            String mediaType = response.headers().firstValue("content-type").orElse("text/html");
            String html = sanitize(response.body(), target, mediaType);
            if (Jsoup.parse(html).text().isBlank()) {
                throw new IOException("Conduct source returned no text");
            }
            return html;
        }
        throw new IOException("Conduct source returned too many redirects");
    }

    private static void requireHttps(URI uri) throws IOException {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IOException("Conduct source must use HTTPS without credentials");
        }
    }

    static URI redirect(URI source, URI current, String location) throws IOException {
        URI target;
        try {
            target = current.resolve(location);
        }
        catch (IllegalArgumentException error) {
            throw new IOException("Invalid conduct redirect", error);
        }
        requireHttps(target);
        if (!source.getHost().equalsIgnoreCase(target.getHost()) || httpsPort(source) != httpsPort(target)) {
            throw new IOException("Conduct redirects must stay on the configured HTTPS origin");
        }
        return target;
    }

    private static int httpsPort(URI uri) {
        return uri.getPort() == -1 ? 443 : uri.getPort();
    }

    static String sanitize(String content, URI source, String mediaType) {
        // Raw file hosts such as raw.githubusercontent.com serve Markdown as text/plain.
        String type = mediaType.toLowerCase(Locale.ROOT).strip();
        if (type.startsWith("text/markdown") || type.startsWith("text/plain")) {
            var parser = Parser.builder().build();
            content = HtmlRenderer.builder().escapeHtml(true).build().render(parser.parse(content));
        }
        var doc = Jsoup.parse(content, source.toString());
        doc.select("script,style,iframe,nav,footer,header,form,svg").remove();
        var main = doc.selectFirst("main");
        String body = main == null ? doc.body().html() : main.html();
        // The page supplies its own h1.
        var fragment = Jsoup.parseBodyFragment(body, source.toString());
        fragment.select("h1").forEach(element -> element.tagName("h2"));
        return Jsoup.clean(fragment.body().html(), source.toString(), TAGS);
    }
}
