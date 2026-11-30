package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import app.kaaj.credential.DocumentType;
import app.kaaj.credential.internal.CredentialReading.Confidence;
import app.kaaj.credential.internal.CredentialReading.Kind;
import app.kaaj.credential.internal.CredentialReading.LicenceType;
import app.kaaj.credential.internal.CredentialVerifier.Context;
import app.kaaj.credential.internal.CredentialVerifier.Decision;
import org.junit.jupiter.api.Test;

/** Every rule of the automatic check, one decision each. Plain Java: no AI, no database, no Spring. */
class CredentialVerifierTest {
    static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    static final String IN_TWO_YEARS = "2028-11-30";

    final CredentialVerifier verifier = new CredentialVerifier(new TradeMatcher(Samples.taxonomy()));

    static Context licenceFor(String profileName) {
        return new Context(DocumentType.DRIVING_LICENCE, profileName, TODAY, number -> false);
    }

    static CredentialReading licence(String name, String category, LicenceType type, String expiry, Confidence confidence) {
        return Samples.licence(name, Samples.LICENCE_NUMBER, category, type, expiry, confidence);
    }

    @Test
    void rahimsClearProfessionalLightVehicleLicenceIsVerified() {
        Decision decision = verifier.decide(Samples.licence(TODAY), licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.reasons()).isEmpty();
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("DRIVING_PRO_LIGHT");
        assertThat(decision.expiresOn()).isEqualTo(TODAY.plusYears(2));
        assertThat(decision.numberKey()).isEqualTo(Samples.LICENCE_NUMBER);
        assertThat(decision.nameScore()).isGreaterThanOrEqualTo(NameMatcher.MATCH);
    }

    @Test
    void aLicenceForSeveralClassesProvesEachOfThem() {
        Decision decision = verifier.decide(
                licence("MD. RAHIM MIA", "Motor Cycle, Light", LicenceType.NON_PROFESSIONAL, IN_TWO_YEARS, Samples.SURE),
                licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.codes()).extracting(code -> code.value())
                .containsExactly("DRIVING_MOTORCYCLE", "DRIVING_LIGHT");
    }

    @Test
    void someoneElsesNameNeedsALookButKeepsTheSuggestedCodes() {
        Decision decision = verifier.decide(
                licence("KARIM UDDIN", "Light", LicenceType.PROFESSIONAL, IN_TWO_YEARS, Samples.SURE),
                licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).containsExactly(ReasonCode.NAME_MISMATCH);
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("DRIVING_PRO_LIGHT");
    }

    @Test
    void aNearMissNameNeedsALook() {
        Decision decision = verifier.decide(
                licence("RAHMAN", "Light", LicenceType.PROFESSIONAL, IN_TWO_YEARS, Samples.SURE), licenceFor("Rahim"));
        assertThat(decision.reasons()).containsExactly(ReasonCode.NAME_MISMATCH);
    }

    @Test
    void aBlurredFieldNeedsALook() {
        Confidence blurredNumber = new Confidence(0.95, 0.55, 0.93, 0.9, 0.94);
        Decision decision = verifier.decide(
                licence("MD. RAHIM MIA", "Light", LicenceType.PROFESSIONAL, IN_TWO_YEARS, blurredNumber),
                licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).containsExactly(ReasonCode.LOW_CONFIDENCE);
    }

    @Test
    void noConfidenceAtAllCountsAsLow() {
        CredentialReading reading = new CredentialReading(Kind.DRIVING_LICENCE, "MD. RAHIM MIA", "Md. Rahim Mia",
                Samples.LICENCE_NUMBER, "Light", LicenceType.PROFESSIONAL, "", IN_TWO_YEARS, null, List.of());
        assertThat(verifier.decide(reading, licenceFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.LOW_CONFIDENCE);
    }

    @Test
    void anExpiredLicenceIsRefused() {
        Decision decision = verifier.decide(
                licence("MD. RAHIM MIA", "Light", LicenceType.PROFESSIONAL, "2026-11-29", Samples.SURE),
                licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.EXPIRED);
        assertThat(decision.reasons()).containsExactly(ReasonCode.EXPIRED);
    }

    @Test
    void aLicenceIsValidOnItsLastDay() {
        Decision decision = verifier.decide(
                licence("MD. RAHIM MIA", "Light", LicenceType.PROFESSIONAL, TODAY.toString(), Samples.SURE),
                licenceFor(Samples.RAHIM));
        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
    }

    @Test
    void anUnclearPastDateIsNotTrustedEnoughToRefuse() {
        Confidence unsureExpiry = new Confidence(0.95, 0.95, 0.93, 0.9, 0.4);
        Decision decision = verifier.decide(
                licence("MD. RAHIM MIA", "Light", LicenceType.PROFESSIONAL, "2020-01-31", unsureExpiry),
                licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).containsExactly(ReasonCode.LOW_CONFIDENCE);
    }

    @Test
    void aLicenceNeedsAnExpiryDateAndBanglaDigitsAreRead() {
        Decision missing = verifier.decide(
                licence("MD. RAHIM MIA", "Light", LicenceType.PROFESSIONAL, "", Samples.SURE), licenceFor(Samples.RAHIM));
        assertThat(missing.reasons()).containsExactly(ReasonCode.EXPIRY_MISSING);

        Decision bangla = verifier.decide(
                licence("MD. RAHIM MIA", "Light", LicenceType.PROFESSIONAL, "২০২৮-০৫-৩১", Samples.SURE),
                licenceFor(Samples.RAHIM));
        assertThat(bangla.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(bangla.expiresOn()).isEqualTo(LocalDate.of(2028, 5, 31));
    }

    @Test
    void aNumberWithTheWrongFormatNeedsALook() {
        CredentialReading reading = Samples.licence("MD. RAHIM MIA", "12345", "Light", LicenceType.PROFESSIONAL,
                IN_TWO_YEARS, Samples.SURE);
        assertThat(verifier.decide(reading, licenceFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.NUMBER_FORMAT);
    }

    @Test
    void anUnknownClassOrLicenceTypeNeedsALook() {
        assertThat(verifier.decide(licence("MD. RAHIM MIA", "Boat", LicenceType.PROFESSIONAL, IN_TWO_YEARS, Samples.SURE),
                licenceFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.CATEGORY_UNKNOWN);
        assertThat(verifier.decide(licence("MD. RAHIM MIA", "Light", LicenceType.NOT_SHOWN, IN_TWO_YEARS, Samples.SURE),
                licenceFor(Samples.RAHIM)).reasons()).as("professional or not?").containsExactly(ReasonCode.CATEGORY_UNKNOWN);
    }

    @Test
    void anotherKindOfDocumentNeedsALook() {
        CredentialReading idCard = new CredentialReading(Kind.OTHER, "MD. RAHIM MIA", "Md. Rahim Mia", "",
                "", LicenceType.NOT_SHOWN, "", "", Samples.SURE, List.of("number", "category", "expiryDate"));
        Decision decision = verifier.decide(idCard, licenceFor(Samples.RAHIM));

        assertThat(decision.status()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(decision.reasons()).startsWith(ReasonCode.WRONG_TYPE);
    }

    @Test
    void theSameLicenceOnAnotherAccountNeedsALook() {
        Context duplicate = new Context(DocumentType.DRIVING_LICENCE, Samples.RAHIM, TODAY,
                number -> number.equals(Samples.LICENCE_NUMBER));
        assertThat(verifier.decide(Samples.licence(TODAY), duplicate).reasons()).containsExactly(ReasonCode.DUPLICATE);
    }

    @Test
    void withoutAProfileNameThereIsNothingToCompare() {
        assertThat(verifier.decide(Samples.licence(TODAY), licenceFor(" ")).reasons()).containsExactly(ReasonCode.NO_PROFILE);
        CredentialReading noName = licence("", "Light", LicenceType.PROFESSIONAL, IN_TWO_YEARS, Samples.SURE);
        assertThat(verifier.decide(noName, licenceFor(Samples.RAHIM)).reasons()).containsExactly(ReasonCode.NAME_MISSING);
    }

    @Test
    void aCertificateProvesItsTradeAndNeedsNoExpiryDate() {
        Context certificate = new Context(DocumentType.VOCATIONAL_CERT, "Rahim Mia", TODAY, number -> false);
        Decision decision = verifier.decide(
                Samples.certificate("MD. RAHIM MIA", "NSDA-2023-004512", "Electrical Installation and Maintenance"),
                certificate);

        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("CERT:electrician");
        assertThat(decision.expiresOn()).isNull();
    }

    @Test
    void aTrainingCertificateCountsAsACertificate() {
        Context training = new Context(DocumentType.TRAINING_CERT, "Rahim Mia", TODAY, number -> false);
        Decision decision = verifier.decide(
                Samples.certificate("MD. RAHIM MIA", "BTEB/123456", "Welding (SMAW)"), training);
        assertThat(decision.status()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(decision.codes()).extracting(code -> code.value()).containsExactly("CERT:welder");
    }

    @Test
    void aCertificateForAnUnknownTradeNeedsALook() {
        Context certificate = new Context(DocumentType.VOCATIONAL_CERT, "Rahim Mia", TODAY, number -> false);
        Decision decision = verifier.decide(
                Samples.certificate("MD. RAHIM MIA", "NSDA-2023-004512", "Advanced Origami"), certificate);
        assertThat(decision.reasons()).containsExactly(ReasonCode.CATEGORY_UNKNOWN);
        assertThat(decision.codes()).isEmpty();
    }

    @Test
    void aLicenceUploadedAsACertificateIsTheWrongType() {
        Context certificate = new Context(DocumentType.VOCATIONAL_CERT, Samples.RAHIM, TODAY, number -> false);
        assertThat(verifier.decide(Samples.licence(TODAY), certificate).reasons()).contains(ReasonCode.WRONG_TYPE);
    }
}
