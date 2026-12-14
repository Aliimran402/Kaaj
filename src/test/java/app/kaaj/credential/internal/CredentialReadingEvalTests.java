package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import app.kaaj.AiEvalSupport;
import app.kaaj.credential.internal.CredentialEvalSamples.Sample;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * M1-1's evaluation set: Gemini ({@link GeminiCredentialReader}, as the app calls it) reads the 30 made-up documents of
 * {@link CredentialEvalSamples}. A reading is right when the kind, the number, the holder's name (as the app's
 * {@link NameMatcher} compares it), the last valid day and the course are all right. At least
 * 27 of the 30 (90 %) must be. Off by default (see {@link AiEvalSupport}):
 * <pre>
 *   .\mvnw.cmd test "-Dtest=CredentialReadingEvalTests" "-Dai-eval=true"
 * </pre>
 */
@Tag("ai-eval")
@EnabledIfSystemProperty(named = "ai-eval", matches = "true")
class CredentialReadingEvalTests extends AiEvalSupport {

    @Autowired CredentialReader reader;

    @Test
    void atLeast27OfThe30SampleDocumentsAreReadRight() {
        List<Sample> samples = CredentialEvalSamples.all();
        List<String> lines = new ArrayList<>();
        int right = 0, kinds = 0, numbers = 0, names = 0, expiries = 0, categories = 0, answered = 0;
        for (Sample sample : samples) {
            long started = System.nanoTime();
            Optional<CredentialReading> answer = reader.read(sample.type(), sample.jpeg(), "image/jpeg");
            long ms = (System.nanoTime() - started) / 1_000_000;
            if (answer.isEmpty()) {
                lines.add("%-14s NO ANSWER (%d ms)".formatted(sample.id(), ms));
                pause();
                continue;
            }
            answered++;
            CredentialReading reading = answer.get();
            boolean kind = reading.kind() == sample.kind();
            boolean number = sample.number().equals(NumberFormats.normalize(reading.number()));
            boolean name = NameMatcher.matches(sample.name(), reading.holderName(), reading.holderNameLatin());
            boolean expiry = sample.expiry() == null ? blank(reading.expiryDate())
                    : sample.expiry().equals(date(reading.expiryDate()));
            boolean category = reading.category() != null && reading.category().toLowerCase(java.util.Locale.ROOT)
                    .contains(sample.category().toLowerCase(java.util.Locale.ROOT));
            boolean all = kind && number && name && expiry && category;
            kinds += kind ? 1 : 0;
            numbers += number ? 1 : 0;
            names += name ? 1 : 0;
            expiries += expiry ? 1 : 0;
            categories += category ? 1 : 0;
            right += all ? 1 : 0;
            lines.add("%-14s %s (%d ms)%s".formatted(sample.id(), all ? "right" : "WRONG", ms, all ? ""
                    : "  kind %s, number %s, name %s/%s, expiry %s, course %s".formatted(reading.kind(), reading.number(),
                            reading.holderName(), reading.holderNameLatin(), reading.expiryDate(), reading.category())));
            pause();
        }
        int total = samples.size();
        report("M1-1 document reading (Gemini)", lines, ("%d of %d read right (%d %%); answered %d; kind %d, number %d,"
                + " name %d, expiry %d, course %d").formatted(right, total, percent(right, total), answered, kinds,
                numbers, names, expiries, categories));
        assertThat(right).as("documents read right").isGreaterThanOrEqualTo(27);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static LocalDate date(String value) {
        try {
            return blank(value) ? null : LocalDate.parse(value.strip());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
