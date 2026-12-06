package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import app.kaaj.shared.Taxonomy;
import org.junit.jupiter.api.Test;

class KeywordsTest {

    /** Just enough of a taxonomy: "driver" and two of its spellings point at two occupations. */
    static final Taxonomy TAXONOMY = new Taxonomy() {
        @Override public List<Occupation> occupations() { return List.of(); }
        @Override public List<Occupation> searchOccupations(String text) { return List.of(); }
        @Override public Optional<Occupation> occupation(String code) { return Optional.empty(); }
        @Override public List<Skill> skills(String occupationCode, String text) { return List.of(); }

        @Override
        public List<Occupation> matchOccupations(String word) {
            return Set.of("driver", "draiver", "ড্রাইভার").contains(word)
                    ? List.of(new Occupation("driver", "Driver", "ড্রাইভার"),
                              new Occupation("bus-driver", "Bus driver", "বাস ড্রাইভার"))
                    : List.of();
        }
    };

    @Test
    void keepsTheWordsThatSayWhichJob() {
        assertThat(texts("Urgent DRIVER job in Mirpur")).containsExactly("driver", "mirpur");
        assertThat(texts("ড্রাইভার চাকরি লাগবে")).containsExactly("ড্রাইভার");
        assertThat(texts("driver lagbe, kaj chai!")).containsExactly("driver");
        assertThat(texts("pickup-driver (Tongi)")).containsExactly("pickup", "driver", "tongi");
    }

    @Test
    void nothingToLookForMeansEveryPost() {
        assertThat(Keywords.parse(null, TAXONOMY).isEmpty()).isTrue();
        assertThat(Keywords.parse("   ", TAXONOMY).isEmpty()).isTrue();
        assertThat(Keywords.parse("a b c ?!", TAXONOMY).isEmpty()).isTrue();   // one-letter words
        assertThat(Keywords.parse("কাজ চাই", TAXONOMY).isEmpty()).isTrue();      // only "work, wanted"
    }

    @Test
    void eachWordOnceAndAtMostFive() {
        assertThat(texts("driver Driver DRIVER")).containsExactly("driver");
        assertThat(texts("one two three four five six seven")).containsExactly("one", "two", "three", "four", "five");
    }

    @Test
    void cutsLongWordsAndLongTexts() {
        assertThat(texts("x".repeat(100))).containsExactly("x".repeat(Keywords.MAX_WORD_LENGTH));
        assertThat(texts("z".repeat(Keywords.MAX_TEXT) + " driver")).containsExactly("z".repeat(Keywords.MAX_WORD_LENGTH));
    }

    @Test
    void writesEachBanglaLetterOneWay() {
        // য় typed as one character (U+09DF) or as য and a nukta: the same word after NFC
        assertThat(texts("নয়াপল্টন")).isEqualTo(texts("নয়াপল্টন"));
        assertThat(texts("নয়াপল্টন")).isEqualTo(texts("নয়াপল্টন"));
    }

    @Test
    void eachWordKnowsTheOccupationsItPointsAt() {
        Keywords keywords = Keywords.parse("draiver mirpur", TAXONOMY);
        assertThat(keywords.words()).extracting(Keywords.Word::occupations)
                .containsExactly(List.of("driver", "bus-driver"), List.of());
    }

    private static List<String> texts(String text) {
        return Keywords.parse(text, TAXONOMY).words().stream().map(Keywords.Word::text).toList();
    }
}
