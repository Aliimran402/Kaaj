package app.kaaj.shared.internal;

import com.google.genai.Client;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Gemini's client for Spring AI's chat model (Gemini Developer API, free tier). Spring AI's own client refuses to start
 * without an API key; this one accepts a missing or empty {@code GEMINI_API_KEY} (for example {@code GEMINI_API_KEY=}
 * in .env), so the app always starts. Features check the key themselves and use their fallback without it, as
 * {@code GeminiCredentialReader} does.
 */
@Configuration(proxyBeanMethods = false)
class GeminiClientConfig {

    /** A key that is never valid: the client is built, but no feature sends anything with it. */
    static final String NO_KEY = "not-set";

    /**
     * Reads the key through the {@link Environment}, not {@code @Value}: this bean is created early, before
     * {@code @Value} placeholders are filled in, so {@code @Value} handed it the text "${spring.ai.google.genai.api-key:}"
     * itself and Gemini answered every call with "API key not valid" (found on the first run with a real key).
     */
    @Bean
    Client googleGenAiClient(Environment environment) {
        String apiKey = environment.getProperty("spring.ai.google.genai.api-key", "");
        return Client.builder().apiKey(StringUtils.hasText(apiKey) ? apiKey : NO_KEY).build();
    }
}
