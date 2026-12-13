package app.kaaj.matching.internal;

import java.util.List;
import java.util.Locale;

/** Model: small helpers for embedding vectors: length 1, pgvector's text form, and cosine similarity. */
final class Vectors {
    private Vectors() {}

    /** The vector scaled to length 1 (an all-zero vector stays as it is). */
    static float[] unit(List<Float> values) {
        float[] vector = new float[values.size()];
        for (int i = 0; i < vector.length; i++) vector[i] = values.get(i);
        return unit(vector);
    }

    static float[] unit(float[] vector) {
        double sum = 0;
        for (float value : vector) sum += (double) value * value;
        if (sum == 0) return vector;
        double norm = Math.sqrt(sum);
        float[] scaled = new float[vector.length];
        for (int i = 0; i < vector.length; i++) scaled[i] = (float) (vector[i] / norm);
        return scaled;
    }

    /** pgvector's text form, "[0.1,0.2,…]", for {@code CAST(:vector AS halfvec)}. */
    static String literal(float[] vector) {
        StringBuilder text = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) text.append(',');
            text.append(String.format(Locale.ROOT, "%.6f", vector[i]));
        }
        return text.append(']').toString();
    }

    /** Cosine similarity of two vectors of the same length; 0 when either is all zeros. */
    static double cosine(float[] a, float[] b) {
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        return normA == 0 || normB == 0 ? 0 : dot / Math.sqrt(normA * normB);
    }
}
