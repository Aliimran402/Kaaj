package app.kaaj.credential.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.DocumentType;
import app.kaaj.shared.DocumentCode;

/** View: the JSON the credential module sends. Controllers turn the model into these records and nothing else. */
final class DocumentViews {
    private DocumentViews() {}

    /**
     * What a job seeker sees of their own document. {@code codes} only once it was verified; {@code readName} is the
     * name Gemini read, so a name mismatch can be understood; the document number stays on the server.
     */
    record DocumentView(
            UUID id, DocumentType type, DocumentStatus status, List<ReasonCode> reasons, List<String> codes,
            String category, LocalDate expiresOn, boolean expiringSoon, String readName,
            String fileName, String fileUrl, boolean fileIsPdf, String note,
            Instant createdAt, Instant updatedAt, Instant checkedAt) {

        static DocumentView of(SeekerDocument d, LocalDate today) {
            DocumentStatus shown = d.shownStatus(today);
            // What it proves (or proved, before it expired); in review it is only the rules' guess, so not shown
            boolean proven = shown == DocumentStatus.VERIFIED || shown == DocumentStatus.EXPIRED;
            boolean expiringSoon = shown == DocumentStatus.VERIFIED && d.getExpiresOn() != null
                    && !d.getExpiresOn().isAfter(today.plusDays(SeekerDocument.REMINDER_DAYS));
            String readName = d.getReading()
                    .map(r -> CredentialVerifier.clean(r.holderName()) != null ? r.holderName() : r.holderNameLatin())
                    .map(CredentialVerifier::clean)
                    .orElse(null);
            String key = d.getFileKey();
            return new DocumentView(d.getId(), d.getType(), shown,
                    shown == DocumentStatus.VERIFIED ? List.of() : d.getReasons(),
                    proven ? codeValues(d) : List.of(), d.getCategory(), d.getExpiresOn(), expiringSoon, readName,
                    d.getFileName(), key == null ? null : "/api/v1/seeker/documents/" + d.getId() + "/file",
                    key != null && key.endsWith(".pdf"), d.getNote(), d.getCreatedAt(), d.getUpdatedAt(),
                    d.getCheckedAt());
        }
    }

    /** One "Verified Skill/Licence" badge, for the profile page. */
    record BadgeView(UUID documentId, DocumentType type, List<String> codes, String category, LocalDate expiresOn) {

        static BadgeView of(CredentialBadge badge) {
            return new BadgeView(badge.documentId(), badge.type(),
                    badge.codes().stream().map(DocumentCode::value).toList(), badge.category(), badge.expiresOn());
        }
    }

    /**
     * A document as the admin reviews it: what Gemini read with its confidence, the rules' reasons, the profile's name
     * to compare (and how close it is), and a link to the photo while it is kept. {@code codes} are the rules'
     * suggestion until the document is verified.
     */
    record AdminDocumentView(
            UUID id, DocumentType type, DocumentStatus status, List<ReasonCode> reasons, List<String> codes,
            String category, LocalDate expiresOn, CredentialReading reading, String profileName, String ownerEmail,
            Double nameScore, String fileName, String fileUrl, boolean fileIsPdf, String note,
            Instant createdAt, Instant updatedAt, Instant checkedAt, Instant reviewedAt) {

        static AdminDocumentView of(DocumentReviewService.Review review) {
            SeekerDocument d = review.document();
            CredentialReading reading = d.getReading().orElse(null);
            Double nameScore = reading == null || review.profileName() == null ? null
                    : Math.round(NameMatcher.score(review.profileName(), reading.holderName(),
                            reading.holderNameLatin()) * 100) / 100.0;
            String key = d.getFileKey();
            return new AdminDocumentView(d.getId(), d.getType(), d.getStatus(), d.getReasons(), codeValues(d),
                    d.getCategory(), d.getExpiresOn(), reading, review.profileName(), review.ownerEmail(), nameScore,
                    d.getFileName(), key == null ? null : "/api/v1/admin/documents/" + d.getId() + "/file",
                    key != null && key.endsWith(".pdf"), d.getNote(), d.getCreatedAt(), d.getUpdatedAt(),
                    d.getCheckedAt(), d.getReviewedAt());
        }
    }

    private static List<String> codeValues(SeekerDocument d) {
        return d.getCodes().stream().map(DocumentCode::value).toList();
    }
}
