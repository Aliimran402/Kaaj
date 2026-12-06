package app.kaaj.shared;

import java.text.Normalizer;
import java.util.Map;

/**
 * Bangla words in Latin letters, the way people write Bangla in Banglish: "রহিম" → "rohim", "প্লাম্বার" → "plambar".
 * Skill certification (M1-1) compares names with it, and the taxonomy search (M2-1) compares Banglish search words with
 * the Bangla occupation names.
 */
public final class Transliteration {

    private Transliteration() {}

    /** Whether the text has any letter from the Bangla block. */
    public static boolean isBangla(String text) {
        return text != null && text.codePoints().anyMatch(c -> c >= 0x0980 && c <= 0x09FF);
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
     * A rough phonetic transliteration of one Bangla word: "রহিম" → "rohim", "হোসেন" → "hosen". A consonant without a
     * vowel sign gets the inherent "o", except at the end of the word, before a hasanta, or before য-ফলা. Anything that
     * isn't Bangla (Latin letters, digits) is left out, so pass Bangla words only ({@link #isBangla}).
     */
    public static String toLatin(String word) {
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
