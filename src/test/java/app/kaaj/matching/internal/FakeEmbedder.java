package app.kaaj.matching.internal;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * A stand-in for Gemini in tests: a bag of words hashed into {@link Embedder#DIMENSIONS} numbers, so texts that share
 * words (the same occupation and skills) are similar, quickly and without the network or a key. {@link #failing}
 * makes every call fail, like the free quota running out.
 */
class FakeEmbedder implements Embedder {
    static final String MODEL = "fake-bag-of-words";

    final AtomicInteger calls = new AtomicInteger();
    volatile boolean failing;

    @Override
    public String model() {
        return MODEL;
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public Optional<List<float[]>> embed(List<String> texts) {
        calls.incrementAndGet();
        if (failing) return Optional.empty();
        return Optional.of(texts.stream().map(FakeEmbedder::vector).toList());
    }

    static float[] vector(String text) {
        float[] vector = new float[DIMENSIONS];
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+")) {
            if (word.length() >= 3) vector[Math.floorMod(word.hashCode(), DIMENSIONS)] += 1;
        }
        return Vectors.unit(vector);
    }

    /** Puts the fake in Gemini's place for a Spring test. */
    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        @Bean
        @Primary
        FakeEmbedder fakeEmbedder() {
            return new FakeEmbedder();
        }
    }
}
