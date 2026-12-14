package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import app.kaaj.credential.DocumentType;
import app.kaaj.credential.internal.CredentialEvalSamples.Sample;
import org.junit.jupiter.api.Test;

/** M1-1's evaluation set itself, without any AI: 30 readable images whose answers the app's own rules accept. */
class CredentialEvalSamplesTest {

    @Test
    void thirtyDocumentsOfTheTwoPrivateTypesWithAnswersTheRulesAccept() throws IOException {
        List<Sample> samples = CredentialEvalSamples.all();

        assertThat(samples).hasSize(30);
        Map<DocumentType, Long> types = samples.stream()
                .collect(Collectors.groupingBy(Sample::type, Collectors.counting()));
        assertThat(types).containsEntry(DocumentType.PRIVATE_VOCATIONAL_CERT, 15L)
                .containsEntry(DocumentType.PRIVATE_TRAINING_CERT, 15L);
        assertThat(samples).extracting(Sample::number).doesNotHaveDuplicates();
        assertThat(samples).extracting(Sample::name).doesNotHaveDuplicates();

        for (Sample sample : samples) {
            assertThat(ImageIO.read(new ByteArrayInputStream(sample.jpeg()))).as(sample.id()).isNotNull();
            assertThat(sample.jpeg().length).as(sample.id()).isLessThan(3 * 1024 * 1024);   // FileKind.DOCUMENT's limit
            String number = NumberFormats.normalize(sample.number());
            assertThat(NumberFormats.valid(number)).as(sample.id() + " " + number).isTrue();
            assertThat(NameMatcher.matches(sample.name(), sample.name(), null)).as(sample.id()).isTrue();
            assertThat(sample.expiry()).isNull();
            assertThat(sample.issue()).isBefore(LocalDate.of(2026, 1, 1));
        }
    }
}
