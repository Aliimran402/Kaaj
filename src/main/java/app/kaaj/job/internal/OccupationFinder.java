package app.kaaj.job.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import app.kaaj.shared.ScamPatterns;
import app.kaaj.shared.Taxonomy;
import org.springframework.stereotype.Component;

/**
 * Model: finds the Taxonomy occupation inside an employer's free text ("2 jon pickup driver lagbe, Tongi…") for the
 * job-post assistant (M3-5). Each word is looked up with {@link Taxonomy#matchOccupations}, the same spelling-tolerant
 * lookup job search uses, so Bangla, Banglish and English names, aliases and small misspellings all count. The
 * occupation most words point at wins ("pickup" and "driver" both point at the pickup driver); on a tie, the one whose
 * own name the text spells out, then the shortest name ("driver" before "bus driver").
 */
@Component
class OccupationFinder {

    /** The occupation found, and the employer's own words for it ("pickup driver"), for the title. */
    record Match(Taxonomy.Occupation occupation, String words) {}

    private static final Pattern NOT_A_LETTER = Pattern.compile("[^\\p{L}\\p{M}\\u200C\\u200D]+");
    /** Common words in job sentences that are never an occupation. */
    private static final Set<String> SKIP = Set.of("lagbe", "need", "needed", "wanted", "urgent", "hiring", "jon", "the",
            "and", "for", "with", "theke", "porjonto", "beton", "salary", "hajar", "taka", "sokal", "sondha", "bikal",
            "dupur", "raat", "daily", "monthly", "লাগবে", "জন", "বেতন", "টাকা", "হাজার", "থেকে", "সকাল",
            "সন্ধ্যা", "দরকার", "চাই");

    private final Taxonomy taxonomy;

    OccupationFinder(Taxonomy taxonomy) {
        this.taxonomy = taxonomy;
    }

    Optional<Match> occupationIn(String text) {
        List<String> words = words(text);
        if (words.isEmpty()) return Optional.empty();
        Map<String, Taxonomy.Occupation> found = new LinkedHashMap<>();
        Map<String, Set<Integer>> hits = new LinkedHashMap<>();   // occupation code → positions of the words pointing at it
        for (int i = 0; i < words.size(); i++) {
            for (Taxonomy.Occupation occupation : taxonomy.matchOccupations(words.get(i))) {
                found.putIfAbsent(occupation.code(), occupation);
                hits.computeIfAbsent(occupation.code(), code -> new LinkedHashSet<>()).add(i);
            }
        }
        Taxonomy.Occupation best = null;
        for (Taxonomy.Occupation candidate : found.values()) {
            if (best == null || better(candidate, best, hits, text)) best = candidate;
        }
        if (best == null) return Optional.empty();
        return Optional.of(new Match(best, phrase(words, hits.get(best.code()))));
    }

    /** The Taxonomy skill with this name (either language), for a skill the AI named. */
    Optional<Taxonomy.Skill> skill(String occupationCode, String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        String wanted = name.strip();
        List<Taxonomy.Skill> forOccupation = taxonomy.skills(occupationCode, wanted);
        List<Taxonomy.Skill> candidates = forOccupation.isEmpty() && occupationCode != null
                ? taxonomy.skills(null, wanted) : forOccupation;
        return candidates.stream()
                .filter(skill -> skill.en().equalsIgnoreCase(wanted) || skill.bn().equals(wanted))
                .findFirst()
                .or(() -> candidates.size() == 1 ? Optional.of(candidates.getFirst()) : Optional.empty());
    }

    private static boolean better(Taxonomy.Occupation a, Taxonomy.Occupation b, Map<String, Set<Integer>> hits,
                                  String text) {
        int scoreA = hits.get(a.code()).size();
        int scoreB = hits.get(b.code()).size();
        if (scoreA != scoreB) return scoreA > scoreB;
        boolean namedA = spellsOut(text, a);
        boolean namedB = spellsOut(text, b);
        if (namedA != namedB) return namedA;
        return a.en().length() < b.en().length();
    }

    /** The text contains the occupation's English or Bangla name, as written in the Taxonomy. */
    private static boolean spellsOut(String text, Taxonomy.Occupation occupation) {
        String haystack = normal(text);
        return haystack.contains(normal(occupation.en())) || haystack.contains(normal(occupation.bn()));
    }

    /** The longest run of neighbouring words that point at the occupation, in the employer's own spelling. */
    private static String phrase(List<String> words, Set<Integer> positions) {
        int bestStart = -1;
        int bestLength = 0;
        for (int start : positions) {
            int length = 1;
            while (positions.contains(start + length)) length++;
            if (length > bestLength) {
                bestStart = start;
                bestLength = length;
            }
        }
        return String.join(" ", words.subList(bestStart, bestStart + bestLength));
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        if (text == null) return words;
        for (String word : NOT_A_LETTER.split(normal(text))) {
            if (word.codePointCount(0, word.length()) >= 3 && !SKIP.contains(word)) words.add(word);
        }
        return words;
    }

    private static String normal(String text) {
        return ScamPatterns.normalise(text).toLowerCase(Locale.ROOT).strip();
    }
}
