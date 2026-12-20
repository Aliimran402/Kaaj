package app.kaaj.seeker.internal;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import app.kaaj.shared.Taxonomy;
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
 * Gemini ({@code spring.ai.google.genai.chat.model}, the free tier) listens to the voice note (16 kHz mono WAV) and
 * fills a {@link VoiceReading} through Spring AI's structured output, the way M1-1 reads a licence photo. The prompts
 * are in {@code prompts/voice-profile*.st}; the occupation codes come from the shared Taxonomy, so the answer uses
 * Kaaj's codes. What was said is data, and the prompt has no tools.
 * <p>
 * Without {@code GEMINI_API_KEY} nothing is sent and the voice profile reads the browser's transcript with
 * {@link VoiceFacts}. The recording is never stored; on the free tier Google may use what is sent.
 */
@Component
class GeminiVoiceReader implements VoiceReader {
    private static final Logger log = LoggerFactory.getLogger(GeminiVoiceReader.class);

    /** The stand-in key shared GeminiClientConfig uses when GEMINI_API_KEY isn't set. */
    static final String NOT_SET = "not-set";

    private final ChatClient chat;
    private final Resource systemPrompt;
    private final Resource userPrompt;
    private final String occupationList;
    private final boolean enabled;
    private final Duration timeout;
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

    GeminiVoiceReader(ChatClient.Builder builder, Taxonomy taxonomy,
                      @Value("classpath:prompts/voice-profile-system.st") Resource systemPrompt,
                      @Value("classpath:prompts/voice-profile.st") Resource userPrompt,
                      @Value("${spring.ai.google.genai.api-key:}") String apiKey,
                      @Value("${kaaj.voice.read-timeout:PT40S}") Duration timeout) {
        this.systemPrompt = systemPrompt;
        this.userPrompt = userPrompt;
        this.timeout = timeout;
        this.enabled = StringUtils.hasText(apiKey) && !NOT_SET.equals(apiKey);
        this.occupationList = taxonomy.occupations().stream()
                .map(o -> "   " + o.code() + " (" + o.en() + ", " + o.bn() + ")")
                .collect(Collectors.joining("\n"));
        this.chat = builder
                .defaultAdvisors(StructuredOutputValidationAdvisor.builder()
                        .outputType(VoiceReading.class)
                        .maxRepeatAttempts(2)
                        .build())
                .build();
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    @Override
    public Optional<VoiceReading> read(byte[] wav, String transcript, String language) {
        return readAnswer(wav, transcript, language, null);
    }

    @Override
    public Optional<VoiceReading> readAnswer(byte[] wav, String transcript, String language, String question) {
        if (!enabled) return Optional.empty();
        long started = System.nanoTime();
        Future<VoiceReading> call = calls.submit(() -> chat.prompt()
                .system(system -> system.text(systemPrompt).param("occupations", occupationList))
                .user(user -> {
                    user.text(userPrompt)
                            .param("context", question == null ? "" : "The worker is answering a question about "
                                    + question + ". Interpret short replies in this context. Extract other explicit "
                                    + "facts too. Use the last correction. Preferred workplace and home are separate.")
                            .param("language", "en".equals(language) ? "English" : "Bangla")
                            .param("transcript", transcript == null || transcript.isBlank() ? "(none)" : transcript);
                    if (wav != null) user.media(MimeTypeUtils.parseMimeType("audio/wav"), new ByteArrayResource(wav));
                })
                .call()
                .entity(VoiceReading.class));
        try {
            VoiceReading reading = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Gemini read a voice note in {} ms", Duration.ofNanos(System.nanoTime() - started).toMillis());
            return Optional.ofNullable(reading);
        } catch (TimeoutException e) {
            call.cancel(true);
            log.warn("Gemini didn't read a voice note within {}", timeout);
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 429 (free quota), a network error, or output that couldn't be parsed even after the advisor's repeats
            log.warn("Gemini couldn't read a voice note: {}", e.getCause().getClass().getSimpleName());
        }
        return Optional.empty();
    }

    @PreDestroy
    void close() {
        calls.shutdownNow();
    }
}
