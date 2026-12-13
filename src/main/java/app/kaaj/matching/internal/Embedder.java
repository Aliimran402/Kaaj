package app.kaaj.matching.internal;

import java.util.List;
import java.util.Optional;

/**
 * Model: turns texts into embeddings, vectors of their meaning that compare with cosine similarity. The app uses
 * {@link GeminiEmbedder}; tests put a stand-in in its place.
 */
interface Embedder {

    /** The length of every vector; the {@code halfvec(1024)} columns of V310 hold them. */
    int DIMENSIONS = 1024;

    /** The model's name, stored with each vector: vectors of different models don't compare. */
    String model();

    /** False without an API key: nothing is embedded, and matching ranks without the similarity. */
    boolean enabled();

    /**
     * One vector per text, in the same order, each {@link #DIMENSIONS} long and of length 1. Empty when the call
     * failed (a timeout, the free quota, no key): the caller tries again later.
     */
    Optional<List<float[]>> embed(List<String> texts);
}
