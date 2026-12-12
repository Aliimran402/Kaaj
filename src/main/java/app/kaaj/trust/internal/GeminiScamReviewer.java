package app.kaaj.trust.internal;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import app.kaaj.job.JobContent;
import app.kaaj.shared.ScamPatterns;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.StructuredOutputValidationAdvisor;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Gemini (free tier) reads a post that passed the rules into a {@link ScamAssessment}, at temperature 0, through Spring
 * AI's structured output. The prompts are {@code prompts/scam-review-system.st} and {@code prompts/scam-review.st}; the
 * post is fenced as data, its contact details are removed before it is sent (§10.7), and the prompt has no tools, so a
 * post that says "ignore your instructions" can't change what happens: the rules ran first, and Java decides.
 * <p>
 * Without {@code GEMINI_API_KEY}, or with {@code kaaj.screening.ai-check=false}, nothing is sent and screening works on
 * the rules alone. Free-tier content may be used by Google: use made-up sample posts only (context file §13).
 */
@Component
class GeminiScamReviewer implements ScamReviewer {
    private static final Logger log = LoggerFactory.getLogger(GeminiScamReviewer.class);
    private static final String NOT_SET = "not-set";

    private final ChatClient chat;
    private final Resource userPrompt;
    private final boolean enabled;
    private final Duration timeout;
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

    GeminiScamReviewer(ChatClient.Builder builder,
                       @Value("classpath:prompts/scam-review-system.st") Resource systemPrompt,
                       @Value("classpath:prompts/scam-review.st") Resource userPrompt,
                       @Value("${spring.ai.google.genai.api-key:}") String apiKey,
                       @Value("${kaaj.screening.ai-check:true}") boolean aiCheck,
                       @Value("${kaaj.screening.timeout:PT30S}") Duration timeout) {
        this.userPrompt = userPrompt;
        this.timeout = timeout;
        this.enabled = aiCheck && StringUtils.hasText(apiKey) && !NOT_SET.equals(apiKey);
        this.chat = builder
                .defaultSystem(systemPrompt)
                .defaultAdvisors(StructuredOutputValidationAdvisor.builder()
                        .outputType(ScamAssessment.class)
                        .maxRepeatAttempts(2)
                        .build())
                .build();
        if (!enabled) log.warn("The AI scam check is off (no GEMINI_API_KEY or kaaj.screening.ai-check=false): "
                + "screening decides on the rules alone.");
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    @Override
    public Outcome review(JobContent post) {
        if (!enabled) return Outcome.notAsked();
        String wage = post.wageMin() == null ? "not given"
                : "Tk " + post.wageMin() + "-" + post.wageMax() + " " + post.wagePeriod();
        String text = ScamPatterns.removeContacts(post.allText()) + "\nWage: " + wage + "\nHours: " + post.hours();
        Future<ScamAssessment> call = calls.submit(() -> chat.prompt()
                .options(GoogleGenAiChatOptions.builder().temperature(0.0))
                .user(user -> user.text(userPrompt).param("post", text))
                .call()
                .entity(ScamAssessment.class));
        try {
            ScamAssessment assessment = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return assessment == null || assessment.risk() == null ? Outcome.failed() : Outcome.answered(assessment);
        } catch (TimeoutException e) {
            call.cancel(true);
            log.warn("The AI scam check of job {} didn't answer within {}", post.id(), timeout);
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            log.warn("The AI scam check of job {} failed ({})", post.id(), e.getCause().getClass().getSimpleName());
        }
        return Outcome.failed();
    }

    @PreDestroy
    void close() {
        calls.shutdownNow();
    }
}
