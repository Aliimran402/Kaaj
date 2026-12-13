package app.kaaj.matching.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Model: every {@code kaaj.matching.sweep-every} (5 minutes), embeds the profiles and live posts whose vector is
 * missing, of another model, or older than their last change: edits of live posts, events lost in a restart, a key
 * added later, and a new {@code kaaj.matching.embedding-model} (then everything is embedded again, a few batches per
 * run). Without a key it does nothing.
 */
@Component
class EmbeddingSweep {
    private static final Logger log = LoggerFactory.getLogger(EmbeddingSweep.class);

    private final Embedder embedder;
    private final EmbeddingStore store;
    private final Embeddings embeddings;
    private final int batches;

    EmbeddingSweep(Embedder embedder, EmbeddingStore store, Embeddings embeddings,
                   @Value("${kaaj.matching.sweep-batches:10}") int batches) {
        this.embedder = embedder;
        this.store = store;
        this.embeddings = embeddings;
        this.batches = batches;
    }

    @Scheduled(initialDelayString = "${kaaj.matching.sweep-delay:PT1M}",
               fixedDelayString = "${kaaj.matching.sweep-every:PT5M}")
    void sweep() {
        if (!embedder.enabled()) return;
        int profiles = 0, posts = 0;
        for (int i = 0; i < batches; i++) {
            List<UUID> stale = store.staleProfiles(embedder.model(), GeminiEmbedder.BATCH);
            if (stale.isEmpty()) break;
            Map<UUID, Embeddings.Outcome> done = embeddings.refreshProfiles(stale);
            profiles += count(done);
            if (done.containsValue(Embeddings.Outcome.FAILED)) return;   // quota or network: try again next run
        }
        for (int i = 0; i < batches; i++) {
            List<UUID> stale = store.staleJobs(embedder.model(), Instant.now(), GeminiEmbedder.BATCH);
            if (stale.isEmpty()) break;
            Map<UUID, Embeddings.Outcome> done = embeddings.refreshJobs(stale);
            posts += count(done);
            if (done.containsValue(Embeddings.Outcome.FAILED)) break;
        }
        if (profiles + posts > 0) log.info("Matching sweep embedded {} profiles and {} posts", profiles, posts);
    }

    private static int count(Map<UUID, Embeddings.Outcome> done) {
        return (int) done.values().stream().filter(outcome -> outcome == Embeddings.Outcome.EMBEDDED).count();
    }
}
