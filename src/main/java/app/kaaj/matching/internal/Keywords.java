package app.kaaj.matching.internal;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import app.kaaj.shared.Taxonomy;

/**
 * Model: the words of the search box, ready for {@link SearchQuery}. In lower case and NFC (one way of writing each
 * Bangla letter), split at spaces and punctuation, without one-letter words and the words people add to any job search
 * ("job", "চাকরি", "lagbe", ...), each word once, at most {@link #MAX_WORDS}. Each word carries the codes of the
 * occupations it points at in the shared taxonomy ({@link Taxonomy#matchOccupations}), so "draiver" also finds a post
 * in the "driver" category whose title says "গাড়ি চালক". A post must match every word.
 */
record Keywords(List<Word> words) {

    static final Keywords NONE = new Keywords(List.of());

    static final int MAX_WORDS = 5;
    static final int MAX_WORD_LENGTH = 40;
    /** Longer search texts are cut here before they are read: nobody types more into a search box. */
    static final int MAX_TEXT = 200;

    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\u200C\\u200D]+");

    /** Words that say nothing about which job: in English, Banglish and Bangla. */
    private static final Set<String> FILLERS = Stream.of(
                    "a", "an", "the", "and", "or", "of", "for", "in", "at", "on", "to", "with", "near", "me", "my",
                    "job", "jobs", "work", "vacancy", "vacancies", "hiring", "need", "needed", "wanted", "urgent",
                    "kaj", "kaaj", "kaz", "chakri", "chakuri", "chakori", "lagbe", "dorkar", "chai", "niyog", "er", "te",
                    "কাজ", "চাকরি", "চাকুরি", "চাকরী", "লাগবে", "দরকার", "চাই", "নিয়োগ", "জন্য", "এবং", "এর", "তে", "বা", "আর")
            .map(word -> Normalizer.normalize(word, Normalizer.Form.NFC))
            .collect(Collectors.toUnmodifiableSet());

    /** One search word, and the codes of the occupations it points at (none for most words that aren't a trade). */
    record Word(String text, List<String> occupations) {}

    Keywords {
        words = List.copyOf(words);
    }

    static Keywords parse(String text, Taxonomy taxonomy) {
        if (text == null || text.isBlank()) return NONE;
        String cut = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        String normalized = Normalizer.normalize(cut.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
        Set<String> unique = new LinkedHashSet<>();
        for (String word : NOT_A_WORD.split(normalized)) {
            if (word.codePointCount(0, word.length()) > MAX_WORD_LENGTH) {
                word = word.substring(0, word.offsetByCodePoints(0, MAX_WORD_LENGTH));
            }
            if (word.codePointCount(0, word.length()) < 2 || FILLERS.contains(word)) continue;
            unique.add(word);
            if (unique.size() == MAX_WORDS) break;
        }
        return new Keywords(unique.stream()
                .map(word -> new Word(word, taxonomy.matchOccupations(word).stream().map(Taxonomy.Occupation::code).toList()))
                .toList());
    }

    boolean isEmpty() {
        return words.isEmpty();
    }
}
