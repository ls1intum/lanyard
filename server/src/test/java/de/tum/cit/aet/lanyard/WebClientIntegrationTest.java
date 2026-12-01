package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** The application server serves the web client's build from the same image (TEC-5). */
class WebClientIntegrationTest extends ServerIntegration {

    @Test
    void servesClientRoutesFromIndexHtmlAndRevalidatesIt() throws Exception {
        // Spring Boot's welcome page forwards "/" to index.html; MockMvc records the forward instead of following it.
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
        for (String path : new String[] { "/index.html", "/projects", "/manage/projects/42/review" }) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Lanyard test client")))
                    .andExpect(header().string("Cache-Control", "no-cache"))
                    .andExpect(header().string("Content-Security-Policy", containsString("form-action 'self'")));
        }
    }

    @Test
    void cachesFingerprintedAssetsForAYear() throws Exception {
        mvc.perform(get("/assets/app-1234.js")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")))
                .andExpect(header().string("Cache-Control", containsString("immutable")));
    }

    @Test
    void keepsMissingFilesAndServerRoutesAsErrors() throws Exception {
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
        mvc.perform(get("/favicon.png")).andExpect(status().isNotFound());
        mvc.perform(get("/api/unknown")).andExpect(status().isUnauthorized());
    }

    @Test
    void everyServerEndpointIsBehindTheSessionFilter() {
        var routes = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        var prefixes = List.of("/api/", "/login", "/github/", "/webhooks/", "/test/", "/v3/", "/error");
        routes.getHandlerMethods().keySet()
                .forEach(route -> route.getPatternValues()
                        .forEach(path -> assertThat(prefixes.stream().anyMatch(path::startsWith))
                                .as("%s must start with a route in WebClientResources.SERVER_ROUTES", path).isTrue()));
    }
}
