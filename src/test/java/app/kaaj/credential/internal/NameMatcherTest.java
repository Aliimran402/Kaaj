package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The name check, with Latin and Bangla names. */
class NameMatcherTest {

    @Test
    void theSameNameWrittenDifferentlyMatches() {
        assertThat(NameMatcher.matches("Md. Rakib Hasan", "MD. RAKIB HASAN", "")).isTrue();
        assertThat(NameMatcher.matches("Rakib Hasan", "Md Rakib Hasan", "")).as("prefix left out").isTrue();
        assertThat(NameMatcher.matches("Mst. Nusrat Jahan", "MOSAMMAT NUSRAT JAHAN", "")).isTrue();
        assertThat(NameMatcher.matches("Hasan Rakib", "Rakib Hasan", "")).as("order of the words").isTrue();
        assertThat(NameMatcher.matches("Rahim", "Rohim", "")).as("o and a").isTrue();
        assertThat(NameMatcher.matches("Md. Hossain Ali", "Hosen Ali", "")).as("Hossain and Hosen").isTrue();
        assertThat(NameMatcher.matches("Rahman", "Rahaman", "")).isTrue();
    }

    @Test
    void aBanglaNameMatchesItsLatinSpelling() {
        assertThat(NameMatcher.transliterate("রহিম")).isEqualTo("rohim");
        assertThat(NameMatcher.transliterate("হাসান")).isEqualTo("hasan");
        assertThat(NameMatcher.transliterate("মিয়া")).isEqualTo("miya");
        assertThat(NameMatcher.transliterate("হোসেন")).isEqualTo("hosen");

        // A Bangla profile name against a licence printed in English
        assertThat(NameMatcher.matches("মোঃ রাকিব হাসান", "MD. RAKIB HASAN", "Md. Rakib Hasan")).isTrue();
        assertThat(NameMatcher.matches("রহিম মিয়া", "MD. RAHIM MIA", "")).isTrue();
        // A Latin profile name against a certificate printed in Bangla, with Gemini's Latin spelling
        assertThat(NameMatcher.matches("Rahim Mia", "মোঃ রহিম মিয়া", "Md. Rahim Mia")).isTrue();
        // ... and without it: the transliteration alone
        assertThat(NameMatcher.matches("Rahim Mia", "মোঃ রহিম মিয়া", "")).isTrue();
    }

    @Test
    void anotherPersonsNameDoesNotMatch() {
        assertThat(NameMatcher.matches("Rakib Hasan", "Karim Uddin", "")).isFalse();
        assertThat(NameMatcher.matches("Rahim", "Rahman", "")).as("a near miss goes to an admin").isFalse();
        assertThat(NameMatcher.matches("Rahim", "Abdur Rahim Miah", "")).as("a first name only").isFalse();
        assertThat(NameMatcher.matches("Nusrat Jahan", "রাকিব হাসান", "Rakib Hasan")).isFalse();
    }

    @Test
    void noNameIsNoMatch() {
        assertThat(NameMatcher.score("Rakib Hasan", "", null)).isZero();
        assertThat(NameMatcher.score(null, "Rakib Hasan", "Rakib Hasan")).isZero();
        assertThat(NameMatcher.score("Md.", "Md.", "")).as("only a prefix").isZero();
    }
}
