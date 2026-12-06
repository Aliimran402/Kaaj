package app.kaaj.credential.internal;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.kaaj.shared.Transliteration;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;

/**
 * Model: does the name on a document belong to the person whose profile it is? Both names are first brought to one
 * form: lower case, without dots, extra spaces and the common prefixes (Md., Mohammad, Mst., মোঃ, ...), in Latin
 * letters (a Bangla name is transliterated), with common spelling variants made equal (Rahim and Rohim, Hossain and
 * Hosen). Then Jaro-Winkler similarity from Apache Commons Text compares them, in their order and with the words
 * sorted (for "Hasan Rakib" against "Rakib Hasan"). {@link #MATCH} or more is a match; anything less goes to an admin,
 * because a near-miss is either a spelling variant or someone else's document, and only a person can tell.
 */
final class NameMatcher {
    private NameMatcher() {}

    static final double MATCH = 0.9;

    private static final JaroWinklerSimilarity JARO_WINKLER = new JaroWinklerSimilarity();
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}]+");

    /** Titles and the Md./Mst. prefixes that one document prints and another leaves out. */
    private static final Set<String> PREFIXES = Set.of(
            "md", "mohd", "mohammad", "mohammed", "muhammad", "muhammed", "mohamed", "mohamad", "mohammod", "muhammod",
            "mst", "most", "mosammat", "mosammot", "mossammat", "mosamat", "musammat", "mrs", "mr", "ms", "miss",
            "মোঃ", "মো", "মোহাম্মদ", "মোহাম্মাদ", "মুহাম্মদ", "মুহাম্মাদ", "মোছাঃ", "মোছা", "মোসাম্মৎ", "মোসাম্মাৎ",
            "মোসাঃ", "মিসেস", "জনাব");

    /**
     * The best similarity, from 0 to 1, between the profile's name and the document's name, as printed or in Latin
     * letters.
     */
    static double score(String profileName, String printedName, String latinName) {
        return Math.max(similarity(profileName, printedName), similarity(profileName, latinName));
    }

    static boolean matches(String profileName, String printedName, String latinName) {
        return score(profileName, printedName, latinName) >= MATCH;
    }

    static double similarity(String a, String b) {
        List<String> left = key(a);
        List<String> right = key(b);
        if (left.isEmpty() || right.isEmpty()) return 0;
        double inOrder = JARO_WINKLER.apply(String.join(" ", left), String.join(" ", right));
        double sorted = JARO_WINKLER.apply(String.join(" ", left.stream().sorted().toList()),
                String.join(" ", right.stream().sorted().toList()));
        return Math.max(inOrder, sorted);
    }

    /** The comparable words of a name: no prefixes, Latin letters, spelling variants made equal. */
    static List<String> key(String name) {
        List<String> words = new ArrayList<>();
        if (name == null) return words;
        Matcher matcher = WORD.matcher(Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            if (PREFIXES.contains(word)) continue;
            String latin = isBangla(word) ? transliterate(word) : stripAccents(word);
            String sounds = phonetic(latin);
            if (!sounds.isEmpty() && !PREFIXES.contains(latin)) words.add(sounds);
        }
        return words;
    }

    // ---- Latin spelling variants

    /**
     * One spelling for sounds that names write in several ways: aspirates (kh, th, sh, ...), z/j, v/b, y/i, ee/i,
     * oo/u, ai/e, double letters, a final h after a vowel, and o/a (the Bangla inherent vowel is written either way).
     */
    static String phonetic(String latin) {
        String s = latin.replaceAll("[^a-z]", "");
        s = s.replace("chh", "c").replace("ch", "c").replace("kh", "k").replace("gh", "g").replace("jh", "j")
                .replace("th", "t").replace("dh", "d").replace("ph", "f").replace("bh", "b").replace("sh", "s")
                .replace("rh", "r");
        s = s.replace('z', 'j').replace('v', 'b').replace('q', 'k').replace('w', 'o').replace('y', 'i');
        s = s.replace("ee", "i").replace("oo", "u").replace("ou", "o").replace("ai", "e");
        s = s.replaceAll("(.)\\1+", "$1");
        s = s.replaceAll("([aeiou])h$", "$1");
        return s.replace('o', 'a');
    }

    private static String stripAccents(String word) {
        return Normalizer.normalize(word, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    // ---- Bangla to Latin letters (shared with the taxonomy search, M2-1)

    private static boolean isBangla(String word) {
        return Transliteration.isBangla(word);
    }

    /** "রহিম" → "rohim", "হোসেন" → "hosen": see {@link Transliteration#toLatin}. */
    static String transliterate(String word) {
        return Transliteration.toLatin(word);
    }
}
