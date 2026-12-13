package app.kaaj.matching.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import app.kaaj.shared.DocumentCode;

/**
 * Model: the re-ranking after the score (context file §10.5, stage 4). New posts (feed) and new profiles (applicants)
 * get a boost that falls to 0 over {@code new-boost-days}; a person whose verified documents meet the post's
 * requirement, or who holds the certificate of its trade, gets {@code verified-boost}; and the feed's top 10 holds at
 * most {@code employer-cap} posts of one employer. The score shown is the result, 0 to 1, with two decimals.
 */
final class Ranking {
    private Ranking() {}

    /** The boost for something {@code since} old: the full boost when new, 0 after the boost days. */
    static double newBoost(Instant since, Instant now, MatchSettings settings) {
        if (since == null || settings.newBoostDays() <= 0) return 0;
        double age = (double) Duration.between(since, now).toMillis() / Duration.ofDays(settings.newBoostDays()).toMillis();
        if (age < 0) return settings.newBoost();
        return age >= 1 ? 0 : settings.newBoost() * (1 - age);
    }

    /** For verified documents that meet what the post asks for, or a certificate of the post's own trade. */
    static double verifiedBoost(MatchFacts.Seeker me, MatchFacts.Job job, boolean documentsMet, MatchSettings settings) {
        if (!job.requiredDocuments().isEmpty() && documentsMet) return settings.verifiedBoost();
        if (job.occupation() != null
                && me.documents().contains(DocumentCode.certificate(job.occupation()))) return settings.verifiedBoost();
        return 0;
    }

    /** The score as shown: 0 to 1, two decimals. */
    static double shown(double score) {
        return Math.round(Math.clamp(score, 0.0, 1.0) * 100) / 100.0;
    }

    /**
     * Keeps the order, but lets at most {@code cap} items of one employer into the first {@code top} places; the ones
     * held back follow right after, still in order.
     */
    static <T> List<T> capPerEmployer(List<T> sorted, Function<T, UUID> employerOf, int cap, int top) {
        List<T> first = new ArrayList<>();
        List<T> held = new ArrayList<>();
        List<T> rest = new ArrayList<>();
        Map<UUID, Integer> counts = new HashMap<>();
        for (T item : sorted) {
            if (first.size() >= top) {
                rest.add(item);
                continue;
            }
            int count = counts.getOrDefault(employerOf.apply(item), 0);
            if (count < cap) {
                first.add(item);
                counts.put(employerOf.apply(item), count + 1);
            } else {
                held.add(item);
            }
        }
        List<T> result = new ArrayList<>(sorted.size());
        result.addAll(first);
        result.addAll(held);
        result.addAll(rest);
        return result;
    }
}
