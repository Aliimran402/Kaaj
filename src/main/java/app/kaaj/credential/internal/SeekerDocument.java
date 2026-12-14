package app.kaaj.credential.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.DocumentType;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.DocumentCode;
import app.kaaj.shared.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.SQLRestriction;
import org.springframework.data.domain.Persistable;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Model: a job seeker's private certificate and its check (table {@code seeker_document}, migration V110). Every
 * status change goes through this class (see {@link DocumentStatus} for the flow), so the rules the database CHECKs
 * enforce always hold. A method that makes the result final returns the photo's key, for the caller to delete the file
 * once the transaction has committed.
 */
@Entity
@Table(name = "seeker_document")
@SQLRestriction("doc_type in ('PRIVATE_VOCATIONAL_CERT', 'PRIVATE_TRAINING_CERT')")
class SeekerDocument implements Persistable<UUID> {
    /** Dates are Bangladesh dates: a licence valid "until 31 May" is valid all of 31 May in Dhaka. */
    static final ZoneId BANGLADESH = ZoneId.of("Asia/Dhaka");
    /** The reminder comes this many days before the expiry date. */
    static final int REMINDER_DAYS = 30;

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    @Id private UUID id;
    private UUID userId;
    @Enumerated(EnumType.STRING) @Column(name = "doc_type") private DocumentType type;
    private String category;
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] codes = {};
    @Column(name = "doc_number") private String docNumber;
    private LocalDate expiresOn;
    private String fileKey;
    private String fileName;
    private UUID uploadKey;
    @Enumerated(EnumType.STRING) private DocumentStatus status;
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] reasons = {};
    @Column(name = "reading") @ColumnTransformer(write = "?::jsonb") private String readingJson;
    private String note;
    @Column(name = "reviewed_by") private UUID reviewedBy;
    private Instant reviewedAt;
    private Instant checkStartedAt;
    private Instant checkedAt;
    private Instant remindedAt;
    private Instant createdAt;
    private Instant updatedAt;

    // The id is set here, not by the database, so tell Spring Data whether the row exists yet (insert vs update).
    @Transient private boolean isNew = true;

    protected SeekerDocument() {}

    /** A new upload, waiting for the background check. */
    static SeekerDocument upload(UUID userId, DocumentType type, String fileKey, String fileName, Instant now) {
        SeekerDocument d = new SeekerDocument();
        d.id = UuidV7.next();
        d.userId = userId;
        d.type = type;
        d.fileKey = fileKey;
        d.fileName = shorten(fileName, 200);
        d.status = DocumentStatus.PENDING;
        d.createdAt = now;
        d.updatedAt = now;
        return d;
    }

    /**
     * The background check takes the document, so two checks never read it at once. A check that started
     * {@code staleAfter} ago or earlier probably died (a restart): it may be taken again.
     */
    boolean claim(Instant now, java.time.Duration staleAfter) {
        if (status != DocumentStatus.PENDING) return false;
        if (checkStartedAt != null && checkStartedAt.isAfter(now.minus(staleAfter))) return false;
        checkStartedAt = now;
        return true;
    }

    /**
     * Records the automatic check: what Gemini read (null when it couldn't read it) and what the rules decided.
     *
     * @return the photo's key when the result is final (verified, or expired), for deleting the file; otherwise null
     */
    String recordCheck(CredentialReading reading, CredentialVerifier.Decision decision, Instant now) {
        requireStatus(DocumentStatus.PENDING);
        readingJson = reading == null || decision.status() == DocumentStatus.REJECTED ? null : JSON.writeValueAsString(reading);
        reasons = decision.reasons().stream().map(Enum::name).toArray(String[]::new);
        codes = decision.codes().stream().map(DocumentCode::value).toArray(String[]::new);
        category = shorten(decision.category(), 200);
        docNumber = shorten(decision.numberKey(), 40);
        expiresOn = decision.expiresOn();
        status = decision.status();
        if (status == DocumentStatus.REJECTED) note = ReasonCode.WRONG_TYPE.name();
        checkedAt = now;
        updatedAt = now;
        return releaseFileIfDone();
    }

    /**
     * A new photo for a document the rules couldn't verify: it is checked again from the start.
     *
     * @return the replaced photo's key, for deleting the file
     */
    String retake(String newFileKey, String newFileName, Instant now) {
        requireStatus(DocumentStatus.NEEDS_REVIEW);
        String replaced = fileKey;
        fileKey = newFileKey;
        fileName = shorten(newFileName, 200);
        status = DocumentStatus.PENDING;
        readingJson = null;
        reasons = new String[0];
        codes = new String[0];
        category = null;
        docNumber = null;
        expiresOn = null;
        checkStartedAt = null;
        checkedAt = null;
        updatedAt = now;
        return replaced;
    }

    /**
     * An admin verifies a document the rules couldn't. {@code codes} and {@code expiresOn} are what the admin
     * confirmed (usually what Gemini read, corrected where needed).
     *
     * @return the photo's key, for deleting the file
     */
    String approve(UUID adminId, Collection<DocumentCode> confirmedCodes, LocalDate confirmedExpiry, String adminNote,
                   LocalDate today, Instant now) {
        requireStatus(DocumentStatus.NEEDS_REVIEW);
        if (confirmedCodes.isEmpty()) throw ApiException.badRequest("credential.codes.required");
        if (confirmedExpiry != null && confirmedExpiry.isBefore(today)) throw ApiException.conflict("credential.expired");
        codes = confirmedCodes.stream().map(DocumentCode::value).distinct().toArray(String[]::new);
        expiresOn = confirmedExpiry;
        note = shorten(clean(adminNote), 500);
        reviewedBy = adminId;
        reviewedAt = now;
        status = DocumentStatus.VERIFIED;
        updatedAt = now;
        return releaseFileIfDone();
    }

    /**
     * An admin rejects a document the rules couldn't verify; the note is the reason the job seeker sees.
     *
     * @return the photo's key, for deleting the file
     */
    String reject(UUID adminId, String reason, Instant now) {
        requireStatus(DocumentStatus.NEEDS_REVIEW);
        String cleanReason = clean(reason);
        if (cleanReason == null) throw ApiException.badRequest("credential.reject.note-required");
        note = shorten(cleanReason, 500);
        reviewedBy = adminId;
        reviewedAt = now;
        status = DocumentStatus.REJECTED;
        updatedAt = now;
        return releaseFileIfDone();
    }

    /** The daily job: a verified document whose last valid day has passed is now expired. */
    boolean expireIfPast(LocalDate today, Instant now) {
        if (status != DocumentStatus.VERIFIED || expiresOn == null || !expiresOn.isBefore(today)) return false;
        status = DocumentStatus.EXPIRED;
        updatedAt = now;
        return true;
    }

    /** The daily job: true once, when a verified document expires within {@link #REMINDER_DAYS} days. */
    boolean remindIfDue(LocalDate today, Instant now) {
        if (status != DocumentStatus.VERIFIED || expiresOn == null || remindedAt != null) return false;
        if (expiresOn.isBefore(today) || expiresOn.isAfter(today.plusDays(REMINDER_DAYS))) return false;
        remindedAt = now;
        return true;
    }

    /** It gives a badge: verified and still valid today. */
    boolean isBadge(LocalDate today) {
        return status == DocumentStatus.VERIFIED && (expiresOn == null || !expiresOn.isBefore(today));
    }

    /** The status to show: a verified document past its last valid day shows as expired before the daily job runs. */
    DocumentStatus shownStatus(LocalDate today) {
        return status == DocumentStatus.VERIFIED && !isBadge(today) ? DocumentStatus.EXPIRED : status;
    }

    CredentialBadge toBadge() {
        return new CredentialBadge(id, type, getCodes(), category, expiresOn);
    }

    private String releaseFileIfDone() {
        if (status.keepsFile()) return null;
        String released = fileKey;
        fileKey = null;
        return released;
    }

    private void requireStatus(DocumentStatus expected) {
        if (status != expected) throw ApiException.conflict("credential.status.invalid-move");
    }

    private static String clean(String text) {
        if (text == null) return null;
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    private static String shorten(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }

    @PostLoad
    @PostPersist
    void markNotNew() { isNew = false; }

    UUID getUserId() { return userId; }
    DocumentType getType() { return type; }
    String getCategory() { return category; }
    List<DocumentCode> getCodes() { return Arrays.stream(codes).map(DocumentCode::new).toList(); }
    LocalDate getExpiresOn() { return expiresOn; }
    String getFileKey() { return fileKey; }
    String getFileName() { return fileName; }
    /** The Idempotency-Key of the request that sent the current photo (upload or retake), if it had one. */
    UUID getUploadKey() { return uploadKey; }
    void setUploadKey(UUID uploadKey) { this.uploadKey = uploadKey; }
    DocumentStatus getStatus() { return status; }
    List<ReasonCode> getReasons() { return Arrays.stream(reasons).map(ReasonCode::valueOf).toList(); }
    Optional<CredentialReading> getReading() {
        return readingJson == null ? Optional.empty() : Optional.of(JSON.readValue(readingJson, CredentialReading.class));
    }
    String getNote() { return note; }
    Instant getReviewedAt() { return reviewedAt; }
    Instant getCheckedAt() { return checkedAt; }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
}
