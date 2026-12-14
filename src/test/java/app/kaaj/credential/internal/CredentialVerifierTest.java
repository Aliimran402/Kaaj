package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import app.kaaj.credential.DocumentType;
import app.kaaj.credential.internal.CredentialReading.Confidence;
import app.kaaj.credential.internal.CredentialReading.Kind;
import app.kaaj.credential.internal.CredentialVerifier.Context;
import app.kaaj.credential.internal.CredentialVerifier.Decision;
import org.junit.jupiter.api.Test;

/** Every rule of the automatic check, one decision each. Plain Java: no AI, no database, no Spring. */
class CredentialVerifierTest {
    static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    static final String IN_TWO_YEARS = "2028-11-30";

    final CredentialVerifier verifier = new CredentialVerifier(new TradeMatcher(Samples.taxonomy()));

    static Context trainingFor(String profileName) {
        return new Context(profileName, TODAY, number -> false);
    }

    static CredentialReading training(String name, String category, String expiry, Confidence confidence) {
        return Samples.training(name, Samples.CERTIFICATE_NUMBER, category, expiry, confidence);
    }

    @Test
    void rahimsPrivateTrainingCertificateIsVerified() {
        Decision decision = verifier.decide(Samples.training(TODAY), trainingFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.reasons()).isEmpty();
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("CERT:welder");
        assertThat(decision.expiresOn()).isEqualTo(TODAY.plusYears(2));
        assertThat(decision.numberKey()).isEqualTo(Samples.CERTIFICATE_NUMBER);
        assertThat(decision.nameScore()).isGreaterThanOrEqualTo(NameMatcher.MATCH);
    }


    @Test
    void someoneElsesNameNeedsALookButKeepsTheSuggestedCodes() {
        Decision decision = verifier.decide(
                training("KARIM UDDIN", "Welding", IN_TWO_YEARS, Samples.SURE),
                trainingFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).containsExactly(ReasonCode.NAME_MISMATCH);
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("CERT:welder");
    }

    @Test
    void aNearMissNameNeedsALook() {
        Decision decision = verifier.decide(
                training("RAHMAN", "Welding", IN_TWO_YEARS, Samples.SURE), trainingFor("Rahim"));
        assertThat(decision.reasons()).containsExactly(ReasonCode.NAME_MISMATCH);
    }

    @Test
    void aBlurredFieldNeedsALook() {
        Confidence blurredNumber = new Confidence(0.95, 0.55, 0.93, 0.9, 0.94);
        Decision decision = verifier.decide(
                training("MD. RAHIM MIA", "Welding", IN_TWO_YEARS, blurredNumber),
                trainingFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).containsExactly(ReasonCode.LOW_CONFIDENCE);
    }

    @Test
    void noConfidenceAtAllCountsAsLow() {
        CredentialReading reading = new CredentialReading(Kind.PRIVATE_TRAINING_CERT, "MD. RAHIM MIA", "Md. Rahim Mia",
                Samples.CERTIFICATE_NUMBER, "Welding", "", IN_TWO_YEARS, null, List.of());
        assertThat(verifier.decide(reading, trainingFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.LOW_CONFIDENCE);
    }

    @Test
    void anExpiredCertificateIsRefused() {
        Decision decision = verifier.decide(
                training("MD. RAHIM MIA", "Welding", "2026-11-29", Samples.SURE),
                trainingFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.EXPIRED);
        assertThat(decision.reasons()).containsExactly(ReasonCode.EXPIRED);
    }

    @Test
    void aCertificateIsValidOnItsLastDay() {
        Decision decision = verifier.decide(
                training("MD. RAHIM MIA", "Welding", TODAY.toString(), Samples.SURE),
                trainingFor(Samples.RAHIM));
        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
    }

    @Test
    void anUnclearPastDateIsNotTrustedEnoughToRefuse() {
        Confidence unsureExpiry = new Confidence(0.95, 0.95, 0.93, 0.9, 0.4);
        Decision decision = verifier.decide(
                training("MD. RAHIM MIA", "Welding", "2020-01-31", unsureExpiry),
                trainingFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).containsExactly(ReasonCode.LOW_CONFIDENCE);
    }

    @Test
    void aCertificateMayOmitExpiryAndMayUseBanglaDigits() {
        Decision missing = verifier.decide(
                training("MD. RAHIM MIA", "Welding", "", Samples.SURE), trainingFor(Samples.RAHIM));
        assertThat(missing.reasons()).isEmpty();

        Decision bangla = verifier.decide(
                training("MD. RAHIM MIA", "Welding", "২০২৮-০৫-৩১", Samples.SURE),
                trainingFor(Samples.RAHIM));
        assertThat(bangla.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(bangla.expiresOn()).isEqualTo(LocalDate.of(2028, 5, 31));
    }

    @Test
    void aNumberWithTheWrongFormatNeedsALook() {
        CredentialReading reading = Samples.training("MD. RAHIM MIA", "A!", "Welding", IN_TWO_YEARS, Samples.SURE);
        assertThat(verifier.decide(reading, trainingFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.NUMBER_FORMAT);
    }


    @Test
    void anOutOfScopeDocumentIsRejected() {
        CredentialReading idCard = new CredentialReading(Kind.OTHER, "MD. RAHIM MIA", "Md. Rahim Mia", "",
                "", "", "", Samples.SURE, List.of("number", "category", "expiryDate"));
        Decision decision = verifier.decide(idCard, trainingFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.REJECTED);
        assertThat(decision.reasons()).startsWith(ReasonCode.WRONG_TYPE);
    }

    @Test
    void theSameCertificateOnAnotherAccountNeedsALook() {
        Context duplicate = new Context(Samples.RAHIM, TODAY,
                number -> number.equals(Samples.CERTIFICATE_NUMBER));
        assertThat(verifier.decide(Samples.training(TODAY), duplicate).reasons()).containsExactly(ReasonCode.DUPLICATE);
    }

    @Test
    void withoutAProfileNameThereIsNothingToCompare() {
        assertThat(verifier.decide(Samples.training(TODAY), trainingFor(" ")).reasons()).containsExactly(ReasonCode.NO_PROFILE);
        CredentialReading noName = training("", "Welding", IN_TWO_YEARS, Samples.SURE);
        assertThat(verifier.decide(noName, trainingFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.NAME_MISSING);
    }

    @Test
    void aCertificateProvesItsTradeAndNeedsNoExpiryDate() {
        Context certificate = new Context("Rahim Mia", TODAY, number -> false);
        Decision decision = verifier.decide(
                Samples.certificate("MD. RAHIM MIA", "PVA-2023-004512", "Electrical Installation and Maintenance"),
                certificate);

        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("CERT:electrician");
        assertThat(decision.expiresOn()).isNull();
    }

    @Test
    void aTrainingCertificateCountsAsACertificate() {
        Context training = new Context("Rahim Mia", TODAY, number -> false);
        Decision decision = verifier.decide(
                Samples.certificate("MD. RAHIM MIA", "PVA/123456", "Welding (SMAW)"), training);
        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("CERT:welder");
    }

    @Test
    void aCertificateForAnUnknownTradeNeedsALook() {
        Context certificate = new Context("Rahim Mia", TODAY, number -> false);
        Decision decision = verifier.decide(
                Samples.certificate("MD. RAHIM MIA", "PVA-2023-004512", "Advanced Origami"), certificate);
        assertThat(decision.reasons()).containsExactly(ReasonCode.CATEGORY_UNKNOWN);
        assertThat(decision.codes()).isEmpty();
    }

}
