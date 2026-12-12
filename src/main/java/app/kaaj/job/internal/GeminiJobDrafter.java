package app.kaaj.job.internal;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.StructuredOutputValidationAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Gemini (free tier) writes the {@link JobDraft} through Spring AI's structured output;
 * {@link StructuredOutputValidationAdvisor} asks it to fix an answer that doesn't fit the record, twice at most. The
 * prompts are {@code prompts/job-draft-system.st} (the rules and examples) and {@code prompts/job-draft.st} (the
 * sentence, fenced as data). The prompt has no tools, so text in the sentence can't make the model do anything but write.
 * <p>
 * Without {@code GEMINI_API_KEY} nothing is sent. The answer must come within {@code kaaj.jobs.draft-timeout} (9
 * seconds), so the employer gets a draft in under 10 seconds, from the AI or from the templates. Free-tier content may
 * be used by Google: use made-up sample sentences only (context file §13).
 */
@Component
class GeminiJobDrafter implements JobDrafter {
    private static final Logger log = LoggerFactory.getLogger(GeminiJobDrafter.class);
    private static final String NOT_SET = "not-set";

    private final ChatClient chat;
    private final Resource userPrompt;
    private final boolean enabled;
    private final Duration timeout;
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

    GeminiJobDrafter(ChatClient.Builder builder,
                     @Value("classpath:prompts/job-draft-system.st") Resource systemPrompt,
                     @Value("classpath:prompts/job-draft.st") Resource userPrompt,
                     @Value("${spring.ai.google.genai.api-key:}") String apiKey,
                     @Value("${kaaj.jobs.draft-timeout:PT9S}") Duration timeout) {
        this.userPrompt = userPrompt;
        this.timeout = timeout;
        this.enabled = StringUtils.hasText(apiKey) && !NOT_SET.equals(apiKey);
        this.chat = builder
                .defaultSystem(systemPrompt)
                .defaultAdvisors(StructuredOutputValidationAdvisor.builder()
                        .outputType(JobDraft.class)
                        .maxRepeatAttempts(2)
                        .build())
                .build();
        if (!enabled) log.warn("GEMINI_API_KEY is not set: the job-post assistant writes drafts from templates.");
    }

    @Override
    public Optional<JobDraft> draft(String text, String language) {
        if (!enabled) return Optional.empty();
        long started = System.nanoTime();
        Future<JobDraft> call = calls.submit(() -> chat.prompt()
                .user(user -> user.text(userPrompt).param("language", language).param("text", text))
                .call()
                .entity(JobDraft.class));
        try {
            JobDraft draft = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Gemini wrote a job draft in {} ms", Duration.ofNanos(System.nanoTime() - started).toMillis());
            return Optional.ofNullable(draft);
        } catch (TimeoutException e) {
            call.cancel(true);
            log.warn("Gemini didn't write the job draft within {}; using the template", timeout);
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 429 (free quota), a network error, or an answer that didn't fit the record even after the repeats
            log.warn("Gemini couldn't write the job draft ({}); using the template", e.getCause().getClass().getSimpleName());
        }
        return Optional.empty();
    }

    @PreDestroy
    void close() {
        calls.shutdownNow();
    }
}
