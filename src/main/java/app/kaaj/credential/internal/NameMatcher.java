package app.kaaj.credential.internal;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    // ---- Bangla to Latin letters

    private static boolean isBangla(String word) {
        return word.codePoints().anyMatch(c -> c >= 0x0980 && c <= 0x09FF);
    }

    // ড়, ঢ় and য় by code point: as text they easily get split into a letter plus a nukta
    private static final char RRA = (char) 0x09DC;
    private static final char RHA = (char) 0x09DD;
    private static final char YYA = (char) 0x09DF;

    private static final Map<Character, String> CONSONANTS = Map.ofEntries(
            Map.entry('ক', "k"), Map.entry('খ', "kh"), Map.entry('গ', "g"), Map.entry('ঘ', "gh"), Map.entry('ঙ', "ng"),
            Map.entry('চ', "ch"), Map.entry('ছ', "chh"), Map.entry('জ', "j"), Map.entry('ঝ', "jh"), Map.entry('ঞ', "n"),
            Map.entry('ট', "t"), Map.entry('ঠ', "th"), Map.entry('ড', "d"), Map.entry('ঢ', "dh"), Map.entry('ণ', "n"),
            Map.entry('ত', "t"), Map.entry('থ', "th"), Map.entry('দ', "d"), Map.entry('ধ', "dh"), Map.entry('ন', "n"),
            Map.entry('প', "p"), Map.entry('ফ', "f"), Map.entry('ব', "b"), Map.entry('ভ', "bh"), Map.entry('ম', "m"),
            Map.entry('য', "j"), Map.entry('র', "r"), Map.entry('ল', "l"), Map.entry('শ', "sh"), Map.entry('ষ', "sh"),
            Map.entry('স', "s"), Map.entry('হ', "h"), Map.entry(RRA, "r"), Map.entry(RHA, "rh"), Map.entry(YYA, "y"));

    private static final Map<Character, String> VOWELS = Map.ofEntries(
            Map.entry('অ', "o"), Map.entry('আ', "a"), Map.entry('ই', "i"), Map.entry('ঈ', "i"), Map.entry('উ', "u"),
            Map.entry('ঊ', "u"), Map.entry('ঋ', "ri"), Map.entry('এ', "e"), Map.entry('ঐ', "oi"), Map.entry('ও', "o"),
            Map.entry('ঔ', "ou"));

    private static final Map<Character, String> VOWEL_SIGNS = Map.ofEntries(
            Map.entry('া', "a"), Map.entry('ি', "i"), Map.entry('ী', "i"), Map.entry('ু', "u"), Map.entry('ূ', "u"),
            Map.entry('ৃ', "ri"), Map.entry('ে', "e"), Map.entry('ৈ', "oi"), Map.entry('ো', "o"), Map.entry('ৌ', "ou"));

    private static final char HASANTA = '্';
    private static final char NUKTA = '়';

    /**
     * A rough phonetic transliteration, enough for comparing names: "রহিম" → "rohim", "হোসেন" → "hosen". A consonant
     * without a vowel sign gets the inherent "o", except at the end of the word, before a hasanta, or before য-ফলা.
     */
    static String transliterate(String word) {
        // NFC keeps ো and ৌ as one sign each, and always writes ড়, ঢ় and য় as a letter plus a nukta
        String text = Normalizer.normalize(word, Normalizer.Form.NFC);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
            if (next == NUKTA) {   // ড়, ঢ়, য় written as two characters
                c = switch (c) {
                    case 'ড' -> RRA;
                    case 'ঢ' -> RHA;
                    case 'য' -> YYA;
                    default -> c;
                };
                i++;
                next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
            }
            String consonant = CONSONANTS.get(c);
            if (consonant != null) {
                out.append(consonant);
                if (next == HASANTA) {
                    i++;   // no vowel: part of a conjunct
                } else if (next != 0 && !VOWEL_SIGNS.containsKey(next) && "ংঃঁ".indexOf(next) < 0) {
                    out.append('o');   // the inherent vowel inside the word
                }
                continue;
            }
            if (VOWELS.containsKey(c)) out.append(VOWELS.get(c));
            else if (VOWEL_SIGNS.containsKey(c)) out.append(VOWEL_SIGNS.get(c));
            else if (c == 'ং') out.append("ng");
            else if (c == 'ৎ') out.append('t');
            // ঃ ঁ, hasanta at the end, joiners and anything else: no sound of their own
        }
        return out.toString();
    }
}
