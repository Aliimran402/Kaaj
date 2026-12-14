package app.kaaj.credential.internal;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import app.kaaj.credential.DocumentType;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.StructuredOutputValidationAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;
import org.springframework.util.StringUtils;

/**
 * Gemini (free tier, {@code spring.ai.google.genai.chat.model}) reads the photo or PDF into a
 * {@link CredentialReading} through Spring AI's structured output; {@link StructuredOutputValidationAdvisor} asks the
 * model to fix output that doesn't fit the record, twice at most. The prompts are in {@code prompts/credential-read*.st};
 * the text on the document is data and the prompt has no tools.
 * <p>
 * Without {@code GEMINI_API_KEY} nothing is sent: every document waits for an admin. Free-tier content may be used by
 * Google, so use made-up sample documents only (context file §13).
 */
@Component
class GeminiCredentialReader implements CredentialReader {
    private static final Logger log = LoggerFactory.getLogger(GeminiCredentialReader.class);

    /** The stand-in key shared GeminiClientConfig uses when GEMINI_API_KEY isn't set. */
    static final String NOT_SET = "not-set";

    private final ChatClient chat;
    private final Resource userPrompt;
    private final boolean enabled;
    private final Duration timeout;
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

    GeminiCredentialReader(ChatClient.Builder builder,
                           @Value("classpath:prompts/credential-read-system.st") Resource systemPrompt,
                           @Value("classpath:prompts/credential-read.st") Resource userPrompt,
                           @Value("${spring.ai.google.genai.api-key:}") String apiKey,
                           @Value("${kaaj.credentials.read-timeout:PT45S}") Duration timeout) {
        this.userPrompt = userPrompt;
        this.timeout = timeout;
        this.enabled = StringUtils.hasText(apiKey) && !NOT_SET.equals(apiKey);
        this.chat = builder
                .defaultSystem(systemPrompt)
                .defaultAdvisors(StructuredOutputValidationAdvisor.builder()
                        .outputType(CredentialReading.class)
                        .maxRepeatAttempts(2)
                        .build())
                .build();
        if (!enabled) {
            log.warn("GEMINI_API_KEY is not set: private training certificates are not read automatically, "
                    + "so each one waits for an admin.");
        }
    }

    @Override
    public Optional<CredentialReading> read(DocumentType expected, byte[] content, String mediaType) {
        if (!enabled) return Optional.empty();
        long started = System.nanoTime();
        Future<CredentialReading> call = calls.submit(() -> chat.prompt()
                .user(user -> user.text(userPrompt)
                        .param("expected", expected.name())
                        .media(MimeTypeUtils.parseMimeType(mediaType), new ByteArrayResource(content)))
                .call()
                .entity(CredentialReading.class));
        try {
            CredentialReading reading = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Gemini read a {} in {} ms", expected, Duration.ofNanos(System.nanoTime() - started).toMillis());
            return Optional.ofNullable(reading);
        } catch (TimeoutException e) {
            call.cancel(true);
            log.warn("Gemini didn't read a {} within {}", expected, timeout);
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 429 (free quota), a network error, or output that couldn't be parsed even after the advisor's repeats
            log.warn("Gemini couldn't read a {}: {}", expected, e.getCause().toString());
        }
        return Optional.empty();
    }

    @PreDestroy
    void close() {
        calls.shutdownNow();
    }
}
