package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import app.kaaj.credential.DocumentType;
import app.kaaj.credential.internal.CredentialReading.LicenceType;
import app.kaaj.shared.DocumentCode.LicenceClass;
import org.junit.jupiter.api.Test;

/** The small rules the verifier builds on: number formats, licence classes, certificate trades. */
class CredentialRulesTest {
    final TradeMatcher trades = new TradeMatcher(Samples.taxonomy());

    @Test
    void numbersAreWrittenOneWayThenChecked() {
        assertThat(NumberFormats.normalize(" dk 0123456 l00001 ")).isEqualTo("DK0123456L00001");
        assertThat(NumberFormats.normalize("ডিকে")).isEqualTo("ডিকে");
        assertThat(NumberFormats.normalize("DK০১২৩৪৫৬L০০০০১")).as("Bangla digits").isEqualTo("DK0123456L00001");
        assertThat(NumberFormats.normalize("  ")).isNull();

        assertThat(NumberFormats.valid(DocumentType.DRIVING_LICENCE, "DK0123456L00001")).isTrue();
        assertThat(NumberFormats.valid(DocumentType.DRIVING_LICENCE, "DK-0123456-L00001")).isTrue();
        assertThat(NumberFormats.valid(DocumentType.DRIVING_LICENCE, "12345")).isFalse();
        assertThat(NumberFormats.valid(DocumentType.DRIVING_LICENCE, "DK0123456L0001")).as("a digit short").isFalse();
        assertThat(NumberFormats.valid(DocumentType.DRIVING_LICENCE, null)).isFalse();

        assertThat(NumberFormats.valid(DocumentType.VOCATIONAL_CERT, "NSDA-2023-004512")).isTrue();
        assertThat(NumberFormats.valid(DocumentType.TRAINING_CERT, "BTEB/123456")).isTrue();
        assertThat(NumberFormats.valid(DocumentType.VOCATIONAL_CERT, "AB1")).as("too short").isFalse();
        assertThat(NumberFormats.valid(DocumentType.VOCATIONAL_CERT, "AB--12")).isFalse();
        assertThat(NumberFormats.key("NSDA-2023/004512")).isEqualTo("NSDA2023004512");
    }

    @Test
    void licenceClassesAreFoundInBanglaAndEnglish() {
        assertThat(LicenceCategories.classes("Light")).containsExactly(LicenceClass.LIGHT);
        assertThat(LicenceCategories.classes("Motor Cycle, Light"))
                .containsExactlyInAnyOrder(LicenceClass.MOTORCYCLE, LicenceClass.LIGHT);
        assertThat(LicenceCategories.classes("হালকা")).containsExactly(LicenceClass.LIGHT);
        assertThat(LicenceCategories.classes("ভারী (পেশাদার)")).containsExactly(LicenceClass.HEAVY);
        assertThat(LicenceCategories.classes("MC, LV")).containsExactlyInAnyOrder(LicenceClass.MOTORCYCLE, LicenceClass.LIGHT);
        assertThat(LicenceCategories.classes("L, C")).as("BRTA's class letters")
                .containsExactlyInAnyOrder(LicenceClass.LIGHT, LicenceClass.MOTORCYCLE);
        assertThat(LicenceCategories.classes("Three-Wheeler")).containsExactly(LicenceClass.THREE_WHEELER);
        assertThat(LicenceCategories.classes("Lightning")).as("whole words only").isEmpty();
        assertThat(LicenceCategories.classes("Professional")).isEmpty();
        assertThat(LicenceCategories.classes(null)).isEqualTo(Set.of());
    }

    @Test
    void professionalOrNotComesFromTheModelOrTheWords() {
        assertThat(LicenceCategories.professional(LicenceType.PROFESSIONAL, "Light")).contains(true);
        assertThat(LicenceCategories.professional(LicenceType.NON_PROFESSIONAL, "Professional")).contains(false);
        assertThat(LicenceCategories.professional(LicenceType.NOT_SHOWN, "Non-Professional, Light")).contains(false);
        assertThat(LicenceCategories.professional(LicenceType.NOT_SHOWN, "Professional (Light)")).contains(true);
        assertThat(LicenceCategories.professional(LicenceType.NOT_SHOWN, "অপেশাদার হালকা")).contains(false);
        assertThat(LicenceCategories.professional(LicenceType.NOT_SHOWN, "পেশাদার")).contains(true);
        assertThat(LicenceCategories.professional(LicenceType.NOT_SHOWN, "Light")).isEmpty();
        assertThat(LicenceCategories.professional(null, null)).isEmpty();
    }

    @Test
    void aCertificatesTradeIsMatchedToAnOccupation() {
        assertThat(trades.occupationFor("Electrical Installation and Maintenance")).contains("electrician");
        assertThat(trades.occupationFor("Welding (SMAW) Level 2")).contains("welder");
        assertThat(trades.occupationFor("Driving")).contains("driver");
        assertThat(trades.occupationFor("Refrigeration and Air Conditioning")).contains("ac-technician");
        assertThat(trades.occupationFor("Automotive Mechanic")).contains("motor-mechanic");
        assertThat(trades.occupationFor("Sewing Machine Operation")).contains("sewing-operator");
        assertThat(trades.occupationFor("Plumbing and Pipe Fitting")).contains("plumber");
        assertThat(trades.occupationFor("ওয়েল্ডিং")).as("in Bangla").contains("welder");
        assertThat(trades.occupationFor("Advanced Origami")).isEmpty();
        assertThat(trades.occupationFor("Training Certificate")).as("no trade in it").isEmpty();
        assertThat(trades.occupationFor(null)).isEmpty();
    }
}
