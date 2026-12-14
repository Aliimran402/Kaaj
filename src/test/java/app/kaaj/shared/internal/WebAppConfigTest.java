package app.kaaj.shared.internal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** The packaged web app's pages get index.html; the API, Google sign-in, Swagger UI and files don't. */
class WebAppConfigTest {

    static final String INDEX = "<!doctype html><div id=\"root\"></div>";

    final MockMvc mvc = MockMvcBuilders
            .routerFunctions(WebAppConfig.pages(new ByteArrayResource(INDEX.getBytes(StandardCharsets.UTF_8))))
            .build();

    @Test
    void everyPageOfTheAppGetsIndexHtmlNeverCached() throws Exception {
        for (String page : new String[] {"/", "/login", "/jobs/0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5a6b",
                "/employer/jobs/new", "/admin/cases", "/messages/abc"}) {
            mvc.perform(get(page))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith("text/html"))
                    .andExpect(header().string("Cache-Control", "no-cache"))
                    .andExpect(content().string(INDEX));
        }
    }

    @Test
    void theApiSignInSwaggerAndFilesAreNotPages() throws Exception {
        for (String path : new String[] {"/api/v1/nothing", "/api", "/oauth2/authorization/google",
                "/login/oauth2/code/google", "/swagger-ui/index.html", "/v3/api-docs", "/error",
                "/assets/index-abc123.js", "/favicon.svg"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound());
        }
        mvc.perform(post("/jobs")).andExpect(status().isNotFound());   // only GET is a page
    }
}
