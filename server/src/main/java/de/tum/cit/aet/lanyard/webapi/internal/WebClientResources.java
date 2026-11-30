package de.tum.cit.aet.lanyard.webapi.internal;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the web client's Vite build from {@code classpath:/static/}. The image build copies it there.
 *
 * <p>Vite fingerprints everything under {@code /assets/}, so those files are cached for a year. Every other
 * file, including {@code index.html}, must be revalidated: a stale {@code index.html} would reference assets
 * that no longer exist after a deployment. Paths that are not files fall back to {@code index.html}, so the web
 * client's router handles them, except for the application server's own routes, which keep their 404.
 */
@Configuration
class WebClientResources implements WebMvcConfigurer {
    static final List<String> SERVER_ROUTES = List.of("api", "login", "github", "webhooks", "test", "actuator", "v3");
    private static final String LOCATION = "classpath:/static/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(LOCATION + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(LOCATION)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(false)
                .addResolver(new ClientRouteResolver());
    }

    /** Resolves files as usual and answers client routes with {@code index.html}. */
    private static final class ClientRouteResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            Resource file = super.getResource(path, location);
            if (file != null || !isClientRoute(path)) {
                return file;
            }
            return super.getResource("index.html", location);
        }

        private static boolean isClientRoute(String path) {
            String first = path.split("/", 2)[0];
            String last = path.substring(path.lastIndexOf('/') + 1);
            // A missing file such as /favicon.png stays a 404 instead of returning HTML.
            return !SERVER_ROUTES.contains(first) && !last.contains(".");
        }
    }
}
