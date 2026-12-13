package app.kaaj.matching.internal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.genai.Client;
import com.google.genai.types.ContentEmbedding;
import com.google.genai.types.EmbedContentConfig;
import com.google.genai.types.EmbedContentResponse;
import com.google.genai.types.HttpOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Model: embeddings from Gemini's Developer API (free tier), through the shared {@link Client} of
 * {@code GeminiClientConfig}, with the same {@code GEMINI_API_KEY} as the other AI features. The model is
 * {@code kaaj.matching.embedding-model} ({@code gemini-embedding-2}), asked for {@link #DIMENSIONS} dimensions and the
 * {@code SEMANTIC_SIMILARITY} task, so a profile and a post compare directly. Up to {@link #BATCH} texts go in one call.
 * <p>
 * Without a key nothing is sent and matching ranks without the similarity. Free-tier content may be used by Google:
 * the texts hold no names or contact details ({@link EmbeddingText}), and tests use made-up people only.
 */
@Component
class GeminiEmbedder implements Embedder {
    private static final Logger log = LoggerFactory.getLogger(GeminiEmbedder.class);

    /** The stand-in key GeminiClientConfig uses when GEMINI_API_KEY isn't set. */
    static final String NOT_SET = "not-set";
    /** Texts per call. */
    static final int BATCH = 50;

    private final Client client;
    private final String model;
    private final boolean enabled;
    private final EmbedContentConfig config;

    GeminiEmbedder(Client client,
                   @Value("${kaaj.matching.embedding-model:gemini-embedding-2}") String model,
                   @Value("${spring.ai.google.genai.api-key:}") String apiKey,
                   @Value("${kaaj.matching.embedding-timeout:PT20S}") Duration timeout) {
        this.client = client;
        this.model = model;
        this.enabled = StringUtils.hasText(apiKey) && !NOT_SET.equals(apiKey);
        this.config = EmbedContentConfig.builder()
                .outputDimensionality(DIMENSIONS)
                .taskType("SEMANTIC_SIMILARITY")
                .httpOptions(HttpOptions.builder().timeout((int) timeout.toMillis()).build())
                .build();
        if (!enabled) {
            log.warn("GEMINI_API_KEY is not set: \"Jobs for you\" and ranked applicants rank without the AI similarity.");
        }
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    @Override
    public Optional<List<float[]>> embed(List<String> texts) {
        if (!enabled || texts.isEmpty()) return Optional.empty();
        long started = System.nanoTime();
        List<float[]> vectors = new ArrayList<>(texts.size());
        try {
            for (int from = 0; from < texts.size(); from += BATCH) {
                List<String> batch = texts.subList(from, Math.min(texts.size(), from + BATCH));
                EmbedContentResponse response = client.models.embedContent(model, batch, config);
                List<ContentEmbedding> embeddings = response.embeddings().orElse(List.of());
                if (embeddings.size() != batch.size()) {
                    log.warn("Gemini returned {} embeddings for {} texts", embeddings.size(), batch.size());
                    return Optional.empty();
                }
                for (ContentEmbedding embedding : embeddings) {
                    List<Float> values = embedding.values().orElse(List.of());
                    if (values.size() != DIMENSIONS) {
                        log.warn("Gemini returned a vector of {} dimensions instead of {}", values.size(), DIMENSIONS);
                        return Optional.empty();
                    }
                    vectors.add(Vectors.unit(values));
                }
            }
        } catch (RuntimeException e) {
            // 429 (free quota), a timeout or a network error: the sweep tries again later
            log.warn("Gemini couldn't embed {} texts: {}", texts.size(), e.toString());
            return Optional.empty();
        }
        log.debug("Gemini embedded {} texts in {} ms", texts.size(),
                Duration.ofNanos(System.nanoTime() - started).toMillis());
        return Optional.of(vectors);
    }
}
