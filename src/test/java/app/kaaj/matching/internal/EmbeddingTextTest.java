package app.kaaj.matching.internal;

import static app.kaaj.matching.internal.Personas.codes;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WorkShift;
import org.junit.jupiter.api.Test;

/** What is embedded for a profile and a post: one recipe, both languages, no personal details. Plain Java. */
class EmbeddingTextTest {
    final EmbeddingText texts = new EmbeddingText(TestTaxonomy.terms());

    @Test
    void aProfileBecomesOccupationSkillsDocumentsAndShiftWithoutNameOrPlace() {
        SeekerSummary rahim = Personas.rahim();
        String text = texts.profile(rahim, codes("DRIVING_PRO_LIGHT"));

        assertThat(text).isEqualTo("Occupation: Pickup / truck driver / পিকআপ / ট্রাক ড্রাইভার (5 years)."
                + " Skills: Light vehicle driving / হালকা যান চালানো, Route knowledge – Dhaka / রুট জ্ঞান – ঢাকা."
                + " Documents: professional light vehicle driving licence / পেশাদার হালকা যানের ড্রাইভিং লাইসেন্স."
                + " Shift: day / দিন. Job type: full time / ফুল টাইম.");
        assertThat(text).doesNotContain(rahim.fullName(), "Rahim", "Tongi", "18000", "18,000");
    }

    @Test
    void aSkillOutsideTheTaxonomyIsKeptAsWrittenAndEachSkillOnce() {
        SeekerSummary someone = Personas.seeker("Mina", "cook", List.of("দেশি রান্না", "Bangladeshi cooking", "Pitha"),
                null, null, Set.of(WorkShift.NIGHT, WorkShift.DAY), null, null);
        assertThat(texts.profile(someone, List.of())).isEqualTo("Occupation: Cook / বাবুর্চি."
                + " Skills: Bangladeshi cooking / দেশি রান্না, Pitha. Shift: day / দিন, night / রাত."
                + " Job type: full time / ফুল টাইম.");
    }

    @Test
    void aPostUsesTheSameRecipeAndItsDutiesLoseContactDetails() {
        JobSummary job = Personas.pickupJob();
        String text = texts.job(job, Personas.content(job,
                "Drive our pickup between Tongi and Uttara. Call 01712-345678 or visit https://example.com/apply"));

        assertThat(text).startsWith("Job: Pickup / truck driver / পিকআপ / ট্রাক ড্রাইভার. Title: Pickup driver / পিকআপ চালক.")
                .contains(" Skills: Light vehicle driving / হালকা যান চালানো, Heavy vehicle driving / ভারী যান চালানো.")
                .contains(" Documents: professional light vehicle driving licence / পেশাদার হালকা যানের ড্রাইভিং লাইসেন্স.")
                .contains(" Experience: 2 years. Shift: day / দিন. Job type: full time / ফুল টাইম.")
                .contains(" Duties: Drive our pickup between Tongi and Uttara.")
                .doesNotContain("01712", "345678", "example.com");
    }

    @Test
    void aPostUsesEachNonblankTitleOnce() {
        assertThat(postText(null, " Driver ")).contains(" Title: Driver.");
        assertThat(postText(" চালক ", null)).contains(" Title: চালক.");
        assertThat(postText("Driver ", " Driver")).contains(" Title: Driver.");
        assertThat(postText("  ", null)).doesNotContain(" Title:");
    }

    private String postText(String titleBn, String titleEn) {
        JobSummary job = Personas.job("pickup-driver", titleBn, titleEn, List.of(), null,
                List.of(), null, null, null, null);
        return texts.job(job, null);
    }

    @Test
    void longDutiesAreCut() {
        JobSummary job = Personas.pickupJob();
        String text = texts.job(job, Personas.content(job, "Load and drive. ".repeat(80)));
        String duties = text.substring(text.indexOf("Duties: ") + "Duties: ".length());
        assertThat(duties.length()).isLessThanOrEqualTo(EmbeddingText.MAX_DUTIES + 2);
        assertThat(duties).endsWith(" …");
    }

    @Test
    void documentsAreWrittenInWords() {
        assertThat(texts.document(new app.kaaj.shared.DocumentCode("DRIVING_MOTORCYCLE")))
                .isEqualTo("motorcycle driving licence / মোটরসাইকেলের ড্রাইভিং লাইসেন্স");
        assertThat(texts.document(new app.kaaj.shared.DocumentCode("CERT:cook"))).isEqualTo("Cook / বাবুর্চি certificate / সনদ");
    }

    @Test
    void theHashChangesOnlyWithTheText() {
        String a = EmbeddingText.hash("Occupation: Cook / বাবুর্চি.");
        assertThat(a).hasSize(64).matches("[0-9a-f]+");
        assertThat(EmbeddingText.hash("Occupation: Cook / বাবুর্চি.")).isEqualTo(a);
        assertThat(EmbeddingText.hash("Occupation: Cook / বাবুর্চি (2 years).")).isNotEqualTo(a);
    }
}
