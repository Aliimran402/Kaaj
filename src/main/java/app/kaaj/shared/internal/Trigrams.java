package app.kaaj.shared.internal;

import java.util.HashSet;
import java.util.Set;

/**
 * Trigram similarity of two words, computed the way PostgreSQL's pg_trgm does it, so the taxonomy (in Java) and the
 * job titles (in SQL) tolerate the same spelling mistakes: each word is padded with two spaces in front and one behind,
 * cut into the three-letter pieces it contains, and the similarity is the share of pieces the two words have in common
 * (0 to 1). "draiver" and "driver" share 5 of their 10 pieces: 0.5.
 */
final class Trigrams {

    private Trigrams() {}

    static Set<String> of(String word) {
        String padded = "  " + word + " ";
        Set<String> trigrams = new HashSet<>();
        for (int i = 0; i + 3 <= padded.length(); i++) trigrams.add(padded.substring(i, i + 3));
        return trigrams;
    }

    static double similarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        long common = a.stream().filter(b::contains).count();
        return (double) common / (a.size() + b.size() - common);
    }

    static double similarity(String a, String b) {
        return similarity(of(a), of(b));
    }
}
