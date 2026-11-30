package app.kaaj.credential.internal;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.Taxonomy.Occupation;
import org.springframework.stereotype.Component;

/**
 * Model: which occupation in the shared {@link Taxonomy} a certificate's trade belongs to ("Electrical Installation
 * and Maintenance" → electrician, "ওয়েল্ডিং" → welder). First the words certificates use for a trade; then words that
 * share their start with an occupation's English or Bangla name ("welding" and "welder"). Nothing close enough → empty,
 * and an admin picks the trade.
 */
@Component
class TradeMatcher {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
    private static final double ENOUGH = 0.5;
    private static final int SAME_START = 4;

    /** Words on certificates that don't say which trade it is. */
    private static final Set<String> NOISE = Set.of("and", "of", "the", "in", "for", "on", "with", "certificate",
            "certification", "course", "training", "level", "national", "skill", "skills", "basic", "advanced", "trade",
            "vocational", "technical", "technology", "program", "programme", "diploma", "nsda", "bteb", "ntvqf", "nvq",
            "cbt", "installation", "maintenance", "operation", "service", "servicing", "general", "short", "month",
            "months", "sertifikat", "সার্টিফিকেট", "সনদ", "সনদপত্র", "প্রশিক্ষণ", "কোর্স", "ও", "এবং");

    /** Trade words that don't share their start with an occupation's name. */
    private static final Map<String, String> TRADE_WORDS = Map.ofEntries(
            Map.entry("electrical", "electrician"), Map.entry("wiring", "electrician"),
            Map.entry("refrigeration", "ac-technician"), Map.entry("conditioning", "ac-technician"),
            Map.entry("rac", "ac-technician"), Map.entry("automotive", "motor-mechanic"),
            Map.entry("automobile", "motor-mechanic"), Map.entry("masonry", "mason"),
            Map.entry("woodworking", "carpenter"), Map.entry("dressmaking", "tailor"),
            Map.entry("sewing", "sewing-operator"), Map.entry("garments", "sewing-operator"),
            Map.entry("garment", "sewing-operator"), Map.entry("culinary", "cook"), Map.entry("food", "cook"),
            Map.entry("chef", "cook"), Map.entry("bakery", "cook"), Map.entry("housekeeping", "cleaner"),
            Map.entry("caregiving", "caregiver"), Map.entry("nursing", "caregiver"), Map.entry("beauty", "beautician"),
            Map.entry("security", "security-guard"), Map.entry("computer", "office-assistant"),
            Map.entry("agriculture", "farm-worker"), Map.entry("farming", "farm-worker"),
            Map.entry("ইলেকট্রিক্যাল", "electrician"), Map.entry("রান্না", "cook"), Map.entry("সেলাই", "sewing-operator"),
            Map.entry("ড্রাইভিং", "driver"), Map.entry("গাড়ি", "driver"));

    private final Taxonomy taxonomy;

    TradeMatcher(Taxonomy taxonomy) {
        this.taxonomy = taxonomy;
    }

    /** The occupation code the trade belongs to, or empty when none is close enough. */
    Optional<String> occupationFor(String trade) {
        List<String> words = words(trade);
        if (words.isEmpty()) return Optional.empty();

        Map<String, Integer> votes = new LinkedHashMap<>();
        for (String word : words) {
            String code = TRADE_WORDS.get(word);
            if (code != null && taxonomy.occupation(code).isPresent()) votes.merge(code, 1, Integer::sum);
        }
        if (!votes.isEmpty()) {
            return votes.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey);
        }

        String best = null;
        double bestScore = 0;
        for (Occupation occupation : taxonomy.occupations()) {
            double score = Math.max(score(words, words(occupation.en())), score(words, words(occupation.bn())));
            if (score > bestScore) {
                bestScore = score;
                best = occupation.code();
            }
        }
        return bestScore >= ENOUGH ? Optional.of(best) : Optional.empty();
    }

    /** The share of the occupation's words the trade has, plus a little for each one, so more matches win ties. */
    private static double score(List<String> trade, List<String> occupation) {
        if (occupation.isEmpty()) return 0;
        int matched = 0;
        for (String name : occupation) {
            if (trade.stream().anyMatch(word -> sameStart(word, name))) matched++;
        }
        return matched == 0 ? 0 : (double) matched / occupation.size() + 0.1 * matched;
    }

    /** "welding" and "welder", "ওয়েল্ডিং" and "ওয়েল্ডার": the shorter word (4+ letters) starts the same way. */
    private static boolean sameStart(String a, String b) {
        int length = Math.min(a.length(), b.length());
        if (length < SAME_START) return a.equals(b);
        int common = 0;
        while (common < length && a.charAt(common) == b.charAt(common)) common++;
        return common >= SAME_START && common >= length - 2;
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        if (text == null) return words;
        Matcher matcher = WORD.matcher(Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            if (!NOISE.contains(word)) words.add(word);
        }
        return words;
    }
}
