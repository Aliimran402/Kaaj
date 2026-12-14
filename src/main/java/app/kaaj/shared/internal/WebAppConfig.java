package app.kaaj.shared.internal;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * The packaged web app (built with {@code ./mvnw -Pweb package}, which copies {@code web/dist} to the jar's
 * {@code static/}). Its files ({@code /assets/…}, {@code /favicon.svg}) are served as static resources; every other page
 * of the app ({@code /}, {@code /jobs/123}, {@code /login}, …) gets {@code index.html}, and React Router shows the page.
 * The API, Google sign-in and Swagger UI keep their own paths, so an unknown {@code /api/...} stays a 404. Controllers
 * are matched first, so no route of the API is ever hidden. In development (no {@code static/index.html}) the Vite
 * server serves the app and none of this is registered.
 */
@Configuration(proxyBeanMethods = false)
class WebAppConfig {

    /** Paths that are never a page of the web app. */
    static final List<String> NOT_APP = List.of("/api", "/oauth2", "/login/oauth2", "/swagger-ui", "/v3/api-docs",
            "/error", "/actuator");

    @Bean
    @ConditionalOnResource(resources = "classpath:static/index.html")
    RouterFunction<ServerResponse> webAppPages() {
        return pages(new ClassPathResource("static/index.html"));
    }

    /** index.html for every page of the app, never cached, so a new release shows at once. */
    static RouterFunction<ServerResponse> pages(Resource index) {
        return RouterFunctions.route(RequestPredicates.GET("/**").and(WebAppConfig::isAppPage),
                request -> ServerResponse.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .cacheControl(CacheControl.noCache())
                        .body(index));
    }

    /** A page of the app: not the API or another server path, and not a file (a last segment without a dot). */
    static boolean isAppPage(ServerRequest request) {
        String path = request.requestPath().pathWithinApplication().value();
        for (String prefix : NOT_APP) {
            if (path.equals(prefix) || path.startsWith(prefix + "/")) return false;
        }
        return !path.substring(path.lastIndexOf('/') + 1).contains(".");
    }
}
