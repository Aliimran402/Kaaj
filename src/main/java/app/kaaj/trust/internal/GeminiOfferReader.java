package app.kaaj.trust.internal;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
class GeminiOfferReader implements OfferReader {
    private static final Logger log = LoggerFactory.getLogger(GeminiOfferReader.class);
    private final ChatClient chat;
    private final Duration timeout;
    private final boolean enabled;
    private final Semaphore capacity = new Semaphore(4);

    GeminiOfferReader(ChatClient.Builder builder,
                      @Value("classpath:prompts/offer-check-system.st") Resource prompt,
                      @Value("${spring.ai.google.genai.api-key:}") String key,
                      @Value("${kaaj.offer-check.ai-enabled:false}") boolean aiEnabled,
                      @Value("${kaaj.offer-check.timeout:PT12S}") Duration timeout) {
        this.chat = builder.defaultSystem(prompt).build();
        this.enabled = aiEnabled && StringUtils.hasText(key) && !"not-set".equals(key);
        this.timeout = timeout;
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    @Override
    public Optional<Reading> read(String redacted) {
        if (!enabled || !capacity.tryAcquire()) return Optional.empty();
        FutureTask<Reading> call = new FutureTask<>(() -> chat.prompt()
                .options(GoogleGenAiChatOptions.builder().temperature(0.0))
                .user(user -> user.text("Untrusted offer text:\n{offer}").param("offer", redacted))
                .call().entity(Reading.class));
        // Keep the concurrency slot until the provider actually stops, even after a timeout.
        Thread.startVirtualThread(() -> {
            try {
                call.run();
            } finally {
                capacity.release();
            }
        });
        try {
            return Optional.ofNullable(call.get(timeout.toMillis(), TimeUnit.MILLISECONDS))
                    .filter(result -> result.findings() != null);
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
        } catch (TimeoutException | ExecutionException e) {
            call.cancel(true);
            Throwable cause = e.getCause() == null ? e : e.getCause();
            log.warn("Offer analysis unavailable ({})", cause.getClass().getSimpleName());
        }
        return Optional.empty();
    }
}
