package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.credential.DocumentType;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.DocumentCode;
import org.junit.jupiter.api.Test;

/** The document's status flow, one test per move. Plain Java: no database, no Spring. */
class SeekerDocumentTest {
    static final Instant NOW = Instant.parse("2026-11-30T06:00:00Z");
    static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    static final UUID ADMIN = UUID.randomUUID();
    static final DocumentCode PRO_LIGHT = DocumentCode.parse("DRIVING_PRO_LIGHT").orElseThrow();

    final CredentialVerifier verifier = new CredentialVerifier(new TradeMatcher(Samples.taxonomy()));

    static SeekerDocument uploaded() {
        return SeekerDocument.upload(UUID.randomUUID(), DocumentType.DRIVING_LICENCE, "document-a.jpg", "licence.jpg", NOW);
    }

    CredentialVerifier.Decision decide(CredentialReading reading, String profileName) {
        return verifier.decide(reading, new CredentialVerifier.Context(DocumentType.DRIVING_LICENCE, profileName, TODAY,
                number -> false));
    }

    /** A document the rules couldn't verify: it waits for an admin with its photo. */
    SeekerDocument inReview() {
        SeekerDocument document = uploaded();
        document.claim(NOW, DocumentChecker.STALE);
        document.recordCheck(Samples.licence(TODAY), decide(Samples.licence(TODAY), "Karim Uddin"), NOW);
        return document;
    }

    @Test
    void anUploadWaitsForTheCheckAndIsCheckedOnce() {
        SeekerDocument document = uploaded();
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.PENDING);
        assertThat(document.getFileKey()).isEqualTo("document-a.jpg");

        assertThat(document.claim(NOW, DocumentChecker.STALE)).isTrue();
        assertThat(document.claim(NOW.plusSeconds(30), DocumentChecker.STALE)).as("already being checked").isFalse();
        assertThat(document.claim(NOW.plus(Duration.ofMinutes(11)), DocumentChecker.STALE)).as("that check died").isTrue();
    }

    @Test
    void aVerifiedDocumentLetsGoOfItsPhotoAndKeepsWhatWasRead() {
        SeekerDocument document = uploaded();
        String toDelete = document.recordCheck(Samples.licence(TODAY), decide(Samples.licence(TODAY), Samples.RAHIM), NOW);

        assertThat(toDelete).isEqualTo("document-a.jpg");
        assertThat(document.getFileKey()).isNull();
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(document.getCodes()).containsExactly(PRO_LIGHT);
        assertThat(document.getExpiresOn()).isEqualTo(TODAY.plusYears(2));
        assertThat(document.getReading()).contains(Samples.licence(TODAY));   // stored as JSON and read back
        assertThat(document.isBadge(TODAY)).isTrue();
        assertThat(document.toBadge().codes()).containsExactly(PRO_LIGHT);
        assertThat(document.claim(NOW, DocumentChecker.STALE)).as("checked: nothing to claim").isFalse();
    }

    @Test
    void aDocumentInReviewKeepsItsPhotoForTheAdmin() {
        SeekerDocument document = inReview();
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(document.getReasons()).containsExactly(ReasonCode.NAME_MISMATCH);
        assertThat(document.getFileKey()).isEqualTo("document-a.jpg");
        assertThat(document.isBadge(TODAY)).isFalse();
    }

    @Test
    void anUnreadableDocumentWaitsForAnAdmin() {
        SeekerDocument document = uploaded();
        assertThat(document.recordCheck(null, CredentialVerifier.Decision.unreadable(), NOW)).isNull();
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(document.getReasons()).containsExactly(ReasonCode.UNREADABLE);
        assertThat(document.getReading()).isEmpty();
    }

    @Test
    void anExpiredLicenceIsRefusedAndItsPhotoDeleted() {
        SeekerDocument document = uploaded();
        CredentialReading expired = Samples.licence("MD. RAHIM MIA", Samples.LICENCE_NUMBER, "Light",
                CredentialReading.LicenceType.PROFESSIONAL, "2025-01-31", Samples.SURE);
        assertThat(document.recordCheck(expired, decide(expired, Samples.RAHIM), NOW)).isEqualTo("document-a.jpg");
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.EXPIRED);
        assertThat(document.isBadge(TODAY)).isFalse();
    }

    @Test
    void aRetakeReplacesTheDocumentInReviewAndStartsAgain() {
        SeekerDocument document = inReview();
        String replaced = document.retake("document-b.jpg", "clearer.jpg", NOW.plusSeconds(60));

        assertThat(replaced).isEqualTo("document-a.jpg");
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.PENDING);
        assertThat(document.getFileKey()).isEqualTo("document-b.jpg");
        assertThat(document.getReasons()).isEmpty();
        assertThat(document.getReading()).isEmpty();
        assertThat(document.claim(NOW.plusSeconds(61), DocumentChecker.STALE)).as("checked again").isTrue();

        SeekerDocument verified = uploaded();
        verified.recordCheck(Samples.licence(TODAY), decide(Samples.licence(TODAY), Samples.RAHIM), NOW);
        assertThatThrownBy(() -> verified.retake("document-c.jpg", "x.jpg", NOW))
                .isInstanceOf(ApiException.class).hasMessage("credential.status.invalid-move");
    }

    @Test
    void anAdminApprovesWithTheCodesAndTheExpiryDate() {
        SeekerDocument document = inReview();
        assertThatThrownBy(() -> document.approve(ADMIN, List.of(), TODAY.plusYears(1), null, TODAY, NOW))
                .hasMessage("credential.codes.required");
        assertThatThrownBy(() -> document.approve(ADMIN, List.of(PRO_LIGHT), null, null, TODAY, NOW))
                .hasMessage("credential.expiry.required");
        assertThatThrownBy(() -> document.approve(ADMIN, List.of(PRO_LIGHT), TODAY.minusDays(1), null, TODAY, NOW))
                .hasMessage("credential.expired");
        assertThatThrownBy(() -> document.approve(ADMIN, List.of(DocumentCode.certificate("welder")), TODAY.plusYears(1),
                null, TODAY, NOW)).hasMessage("credential.code.invalid");
        assertThat(document.getStatus()).as("nothing changed").isEqualTo(DocumentStatus.NEEDS_REVIEW);

        String photo = document.approve(ADMIN, List.of(PRO_LIGHT), TODAY.plusYears(1), "  Name checked by phone ", TODAY, NOW);
        assertThat(photo).isEqualTo("document-a.jpg");
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(document.getNote()).isEqualTo("Name checked by phone");
        assertThat(document.getReviewedAt()).isEqualTo(NOW);
        assertThat(document.getFileKey()).isNull();
        assertThatThrownBy(() -> document.approve(ADMIN, List.of(PRO_LIGHT), TODAY.plusYears(1), null, TODAY, NOW))
                .as("decided once").hasMessage("credential.status.invalid-move");
    }

    @Test
    void aRejectionNeedsAReasonThatTheJobSeekerSees() {
        SeekerDocument document = inReview();
        assertThatThrownBy(() -> document.reject(ADMIN, " ", NOW)).hasMessage("credential.reject.note-required");

        assertThat(document.reject(ADMIN, "This licence belongs to someone else", NOW)).isEqualTo("document-a.jpg");
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.REJECTED);
        assertThat(document.getNote()).isEqualTo("This licence belongs to someone else");
        assertThat(document.getFileKey()).isNull();
    }

    @Test
    void theDailyJobRemindsOnceAndExpiresTheDayAfterTheLastValidDay() {
        SeekerDocument document = uploaded();
        CredentialReading soon = Samples.licence("MD. RAHIM MIA", Samples.LICENCE_NUMBER, "Light",
                CredentialReading.LicenceType.PROFESSIONAL, "2026-12-20", Samples.SURE);
        document.recordCheck(soon, decide(soon, Samples.RAHIM), NOW);

        assertThat(document.remindIfDue(LocalDate.of(2026, 11, 19), NOW)).as("31 days before").isFalse();
        assertThat(document.remindIfDue(LocalDate.of(2026, 11, 20), NOW)).as("30 days before").isTrue();
        assertThat(document.remindIfDue(LocalDate.of(2026, 11, 21), NOW)).as("only once").isFalse();

        assertThat(document.expireIfPast(LocalDate.of(2026, 12, 20), NOW)).as("its last valid day").isFalse();
        assertThat(document.shownStatus(LocalDate.of(2026, 12, 21))).as("shown expired before the job runs")
                .isEqualTo(DocumentStatus.EXPIRED);
        assertThat(document.isBadge(LocalDate.of(2026, 12, 21))).isFalse();
        assertThat(document.expireIfPast(LocalDate.of(2026, 12, 21), NOW)).isTrue();
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.EXPIRED);
        assertThat(document.expireIfPast(LocalDate.of(2026, 12, 22), NOW)).as("only once").isFalse();
    }
}
