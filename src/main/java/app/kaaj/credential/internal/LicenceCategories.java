package app.kaaj.credential.internal;

import java.text.Normalizer;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import app.kaaj.shared.DocumentCode.LicenceClass;

/**
 * Model: the vehicle classes and the licence type in a driving licence's category text, as printed in Bangla or
 * English ("Light, Motor Cycle", "হালকা", "Professional"). BRTA's class letters (H, M, L, C, T) count only when the
 * whole text is made of them, so a stray letter elsewhere can't add a class.
 */
final class LicenceCategories {
    private LicenceCategories() {}

    private static final Map<LicenceClass, List<String>> WORDS = Map.of(
            LicenceClass.MOTORCYCLE, List.of("motorcycle", "motor cycle", "motorbike", "motor bike", "mc",
                    "মোটরসাইকেল", "মোটর সাইকেল"),
            LicenceClass.THREE_WHEELER, List.of("three wheeler", "threewheeler", "3 wheeler", "auto rickshaw",
                    "autorickshaw", "থ্রি হুইলার", "থ্রিহুইলার", "ত্রিচক্র"),
            LicenceClass.LIGHT, List.of("light", "light vehicle", "lv", "lmv", "হালকা"),
            LicenceClass.MEDIUM, List.of("medium", "mv", "মাঝারি", "মধ্যম"),
            LicenceClass.HEAVY, List.of("heavy", "hv", "htv", "ভারী"));

    private static final Map<String, LicenceClass> LETTERS = Map.of(
            "h", LicenceClass.HEAVY, "m", LicenceClass.MEDIUM, "l", LicenceClass.LIGHT,
            "c", LicenceClass.MOTORCYCLE, "t", LicenceClass.THREE_WHEELER);

    /** The vehicle classes named in the text; empty when none could be found. */
    static Set<LicenceClass> classes(String category) {
        Set<LicenceClass> classes = EnumSet.noneOf(LicenceClass.class);
        String text = words(category);
        if (text.isBlank()) return classes;
        String[] tokens = text.strip().split(" ");
        boolean onlyLetters = true;
        for (String token : tokens) onlyLetters &= LETTERS.containsKey(token);
        if (onlyLetters) {
            for (String token : tokens) classes.add(LETTERS.get(token));
            return classes;
        }
        WORDS.forEach((licenceClass, words) -> {
            if (words.stream().anyMatch(word -> text.contains(" " + words(word).strip() + " "))) classes.add(licenceClass);
        });
        return classes;
    }

    /**
     * Professional or not, from the model's answer or else from the words in the category text; empty when neither
     * says. (A professional licence lets the holder drive for pay.)
     */
    static Optional<Boolean> professional(CredentialReading.LicenceType type, String category) {
        if (type == CredentialReading.LicenceType.PROFESSIONAL) return Optional.of(true);
        if (type == CredentialReading.LicenceType.NON_PROFESSIONAL) return Optional.of(false);
        String text = words(category);
        if (text.contains(" non professional ") || text.contains(" nonprofessional ") || text.contains(" অপেশাদার ")) {
            return Optional.of(false);
        }
        if (text.contains(" professional ") || text.contains(" পেশাদার ")) return Optional.of(true);
        return Optional.empty();
    }

    /** " light motor cycle ": lower case, words separated by single spaces, with a space at both ends. */
    private static String words(String text) {
        if (text == null) return " ";
        String composed = Normalizer.normalize(text, Normalizer.Form.NFC);   // one way of writing Bangla vowel signs
        return " " + composed.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").strip() + " ";
    }
}
