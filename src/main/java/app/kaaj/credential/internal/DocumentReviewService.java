package app.kaaj.credential.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.credential.CredentialVerified;
import app.kaaj.identity.AuditLog;
import app.kaaj.identity.UserDirectory;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.DocumentCode;
import app.kaaj.shared.FileStore;
import app.kaaj.shared.Taxonomy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: the admin's quick look at the documents the rules couldn't verify (and the history of the others). Every
 * decision is written to the audit log in the same transaction.
 */
@Service
@Transactional
class DocumentReviewService {

    /** A document as the admin sees it: with the profile's name to compare and the account's email. */
    record Review(SeekerDocument document, String profileName, String ownerEmail) {}

    private final SeekerDocumentRepository documents;
    private final SeekerDirectory seekers;
    private final UserDirectory users;
    private final FileStore files;
    private final Taxonomy taxonomy;
    private final AuditLog auditLog;
    private final ApplicationEventPublisher events;

    DocumentReviewService(SeekerDocumentRepository documents, SeekerDirectory seekers, UserDirectory users,
                          FileStore files, Taxonomy taxonomy, AuditLog auditLog, ApplicationEventPublisher events) {
        this.documents = documents;
        this.seekers = seekers;
        this.users = users;
        this.files = files;
        this.taxonomy = taxonomy;
        this.auditLog = auditLog;
        this.events = events;
    }

    /** One page of a status (NEEDS_REVIEW by default), oldest upload first. */
    @Transactional(readOnly = true)
    CursorPage<Review> queue(DocumentStatus status, String cursor, int size) {
        int pageSize = Math.clamp(size, 1, 100);
        PageRequest page = PageRequest.of(0, pageSize + 1);   // one extra row tells whether there is a next page
        List<SeekerDocument> rows;
        if (cursor == null || cursor.isBlank()) {
            rows = documents.queueFirstPage(status, page);
        } else {
            Cursor after = Cursor.decode(cursor);
            rows = documents.queueAfter(status, after.at(), after.id(), page);
        }
        boolean more = rows.size() > pageSize;
        List<SeekerDocument> items = more ? rows.subList(0, pageSize) : rows;
        String next = more ? new Cursor(items.getLast().getCreatedAt(), items.getLast().getId()).encode() : null;
        return new CursorPage<>(reviews(items), next);
    }

    @Transactional(readOnly = true)
    Map<DocumentStatus, Long> counts() {
        Map<DocumentStatus, Long> counts = new EnumMap<>(DocumentStatus.class);
        for (DocumentStatus status : DocumentStatus.values()) counts.put(status, documents.countByStatus(status));
        return counts;
    }

    @Transactional(readOnly = true)
    Review get(UUID documentId) {
        return reviews(List.of(find(documentId))).getFirst();
    }

    /** The photo, while it is kept (until the result is final). */
    @Transactional(readOnly = true)
    FileStore.FileContent file(UUID documentId) {
        return files.open(find(documentId).getFileKey())
                .orElseThrow(() -> ApiException.notFound("credential.file.missing"));
    }

    /**
     * Verifies a document the rules couldn't. {@code codes} and {@code expiresOn} default to what Gemini read; the
     * admin confirms or corrects them (they are required when Gemini couldn't read the document at all).
     */
    Review approve(UUID adminId, UUID documentId, List<String> codes, LocalDate expiresOn, String note) {
        SeekerDocument document = lock(documentId);
        List<DocumentCode> confirmed = codes == null || codes.isEmpty() ? document.getCodes() : parse(codes);
        for (DocumentCode code : confirmed) {
            boolean knownTrade = code.trade().map(trade -> taxonomy.occupation(trade).isPresent()).orElse(true);
            if (!knownTrade) throw ApiException.badRequest("credential.code.invalid", code.value());
        }
        LocalDate expiry = expiresOn != null ? expiresOn : document.getExpiresOn();
        Instant now = Instant.now();
        String finished = document.approve(adminId, confirmed, expiry, note, DocumentService.today(), now);
        FileCleanup.afterTransaction(files, null, finished);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("type", document.getType().name());
        details.put("codes", String.join(" ", document.getCodes().stream().map(DocumentCode::value).toList()));
        details.put("expiresOn", document.getExpiresOn() == null ? null : document.getExpiresOn().toString());
        details.put("note", document.getNote());
        auditLog.record(adminId, "CREDENTIAL_VERIFIED", "seeker_document:" + documentId, details);
        events.publishEvent(new CredentialVerified(document.getUserId(), documentId, document.getCodes(),
                document.getExpiresOn(), now));
        return reviews(List.of(document)).getFirst();
    }

    /** Rejects a document the rules couldn't verify; the note is the reason the job seeker sees. */
    Review reject(UUID adminId, UUID documentId, String note) {
        SeekerDocument document = lock(documentId);
        String finished = document.reject(adminId, note, Instant.now());
        FileCleanup.afterTransaction(files, null, finished);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("type", document.getType().name());
        details.put("note", document.getNote());
        auditLog.record(adminId, "CREDENTIAL_REJECTED", "seeker_document:" + documentId, details);
        return reviews(List.of(document)).getFirst();
    }

    private static List<DocumentCode> parse(List<String> codes) {
        List<DocumentCode> parsed = new ArrayList<>();
        for (String code : codes) {
            parsed.add(DocumentCode.parse(code == null ? null : code.strip())
                    .orElseThrow(() -> ApiException.badRequest("credential.code.invalid", String.valueOf(code))));
        }
        return parsed;
    }

    /** The documents with their owners' profile names and emails: two queries for the whole page. */
    private List<Review> reviews(List<SeekerDocument> items) {
        List<UUID> owners = items.stream().map(SeekerDocument::getUserId).distinct().toList();
        Map<UUID, String> emails = users.emailsOf(owners);
        Map<UUID, SeekerSummary> profiles = seekers.findAllByOwner(owners);
        return items.stream().map(document -> new Review(document,
                profiles.containsKey(document.getUserId()) ? profiles.get(document.getUserId()).fullName() : null,
                emails.get(document.getUserId()))).toList();
    }

    private SeekerDocument find(UUID documentId) {
        return documents.findById(documentId).orElseThrow(() -> ApiException.notFound("credential.not-found"));
    }

    private SeekerDocument lock(UUID documentId) {
        return documents.lockById(documentId).orElseThrow(() -> ApiException.notFound("credential.not-found"));
    }
}
