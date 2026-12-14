package app.kaaj;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.BeforeAll;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The AI evaluation sets (M1-1 documents, M3-3 voice notes, M3-5 job drafts, M3-6 scam screening) run the app's real
 * Gemini classes with the GEMINI_API_KEY of the environment or of {@code .env}, on made-up samples only: the free tier
 * may keep what it is sent. Off by default; each set is its own class, tagged {@code ai-eval}:
 * <pre>
 *   .\mvnw.cmd test "-Dtest=*EvalTests" "-Dai-eval=true"
 * </pre>
 * Without a key a set is skipped before the app starts. Each set prints one line per sample and its totals, and fails
 * below its threshold. {@code -Dai-eval.pause-ms} (4000 by default) spaces the calls out for the free tier's per-minute
 * limit. Unlike the other tests, these use the key: {@link #geminiKey} puts it back over the empty one of
 * {@code src/test/resources/config/application.properties}.
 */
@SpringBootTest
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false",
        "kaaj.jobs.drafts-per-day=1000"
})
public abstract class AiEvalSupport {

    @DynamicPropertySource
    static void geminiKey(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.google.genai.api-key", () -> {
            String key = key();
            return key == null ? "" : key;
        });
    }

    @BeforeAll
    static void needsAKey() {
        String key = key();
        assumeTrue(key != null && !key.isBlank(), "GEMINI_API_KEY is not set (environment or .env)");
    }

    /** GEMINI_API_KEY from the environment, else from the project's .env (as the app reads it). Never printed. */
    public static String key() {
        String fromEnvironment = System.getenv("GEMINI_API_KEY");
        if (fromEnvironment != null && !fromEnvironment.isBlank()) return fromEnvironment.strip();
        Path file = Path.of(".env");
        if (!Files.exists(file)) return null;
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String value = properties.getProperty("GEMINI_API_KEY");
        return value == null ? null : value.strip();
    }

    /** Waits between two calls, so a set stays under the free tier's requests per minute. */
    protected static void pause() {
        try {
            Thread.sleep(Long.getLong("ai-eval.pause-ms", 4000));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Prints the set's lines and its totals, for the report. */
    protected static void report(String title, List<String> lines, String totals) {
        System.out.println();
        System.out.println("=== " + title + " ===");
        lines.forEach(System.out::println);
        System.out.println("--- " + totals);
        System.out.println();
    }

    /** {@code part} of {@code whole} as a whole percentage. */
    protected static long percent(long part, long whole) {
        return whole == 0 ? 0 : Math.round(100.0 * part / whole);
    }
}
