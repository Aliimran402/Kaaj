package app.kaaj.credential.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.CredentialBadges;
import app.kaaj.credential.CredentialRemoved;
import app.kaaj.credential.DocumentType;
import app.kaaj.identity.AuditLog;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: a job seeker's own private training certificates (upload, retake, remove, the photo) and the public
 * {@link CredentialBadges}. Every call works on the signed-in person's own documents: another person's document is
 * "not found", never "forbidden", so ids can't be probed.
 */
@Service
@Transactional
class DocumentService implements CredentialBadges {
    private final SeekerDocumentRepository documents;
    private final FileStore files;
    private final SeekerDirectory seekers;
    private final UploadLimit uploadLimit;
    private final ApplicationEventPublisher events;
    private final AuditLog auditLog;

    DocumentService(SeekerDocumentRepository documents, FileStore files, SeekerDirectory seekers,
                    UploadLimit uploadLimit, ApplicationEventPublisher events, AuditLog auditLog) {
        this.documents = documents;
        this.files = files;
        this.seekers = seekers;
        this.uploadLimit = uploadLimit;
        this.events = events;
        this.auditLog = auditLog;
    }

    @Transactional(readOnly = true)
    List<SeekerDocument> list(UUID userId) {
        return documents.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /**
     * Stores the photo or PDF and queues the background check. Needs a profile: the name on the document is checked
     * against it.
     */
    SeekerDocument upload(UUID userId, DocumentType type, byte[] content, String originalName) {
        return upload(userId, type, content, originalName, null);
    }

    /**
     * With an {@code Idempotency-Key}, sending the same upload twice (a double tap, a retry after a lost answer) makes
     * one document: the second answer is the first document, and it doesn't count toward the daily limit again.
     */
    SeekerDocument upload(UUID userId, DocumentType type, byte[] content, String originalName, UUID uploadKey) {
        Optional<SeekerDocument> earlier = earlierUpload(userId, uploadKey);
        if (earlier.isPresent()) return earlier.get();
        if (seekers.findByOwner(userId).isEmpty()) throw ApiException.conflict("credential.profile-missing");
        FileStore.StoredFile stored = store(userId, content, originalName);
        SeekerDocument upload = SeekerDocument.upload(userId, type, stored.key(), stored.originalName(), Instant.now());
        upload.setUploadKey(uploadKey);
        SeekerDocument document = documents.save(upload);
        FileCleanup.afterTransaction(files, stored.key(), null);
        events.publishEvent(new DocumentUploaded(document.getId()));
        return document;
    }

    /** A new photo for a document that needs a look: checked again from the start; the old photo is deleted. */
    SeekerDocument retake(UUID userId, UUID documentId, byte[] content, String originalName) {
        return retake(userId, documentId, content, originalName, null);
    }

    /** With an {@code Idempotency-Key}: the same retake sent twice answers with the document as the first one left it. */
    SeekerDocument retake(UUID userId, UUID documentId, byte[] content, String originalName, UUID uploadKey) {
        SeekerDocument document = lockOwn(userId, documentId);
        if (uploadKey != null && uploadKey.equals(document.getUploadKey())) return document;
        if (uploadKey != null && documents.findByUploadKey(uploadKey).isPresent()) {
            throw ApiException.conflict("credential.idempotency-key-used");
        }
        if (document.getStatus() != DocumentStatus.NEEDS_REVIEW) {
            throw ApiException.conflict("credential.status.invalid-move");
        }
        FileStore.StoredFile stored = store(userId, content, originalName);
        String replaced = document.retake(stored.key(), stored.originalName(), Instant.now());
        document.setUploadKey(uploadKey);
        FileCleanup.afterTransaction(files, stored.key(), replaced);
        events.publishEvent(new DocumentUploaded(documentId));
        return document;
    }

    /** Removes the document, its photo and, if it was verified, its badge. */
    void remove(UUID userId, UUID documentId) {
        SeekerDocument document = lockOwn(userId, documentId);
        boolean hadBadge = document.isBadge(today());
        documents.delete(document);
        FileCleanup.afterTransaction(files, null, document.getFileKey());
        if (hadBadge) {
            events.publishEvent(new CredentialRemoved(userId, documentId, document.getCodes(), Instant.now()));
        }
    }

    /**
     * The job seeker's account is being deleted ({@link app.kaaj.identity.AccountDeleted}): every document goes, the
     * photos still kept after the transaction commits, and the admin's audit rows about them (they hold the numbers).
     */
    void deleteAllOf(UUID userId) {
        var all = documents.storedUploads(userId);
        if (all.isEmpty()) return;
        // The account foreign key cascades the row deletion, including retired document types.
        auditLog.forget(all.stream().map(document -> "seeker_document:" + document.getId()).toList());
        for (var document : all) FileCleanup.afterTransaction(files, null, document.getFileKey());
    }

    /** The person's own photo, while it is kept (until the result is final). */
    @Transactional(readOnly = true)
    FileStore.FileContent file(UUID userId, UUID documentId) {
        SeekerDocument document = documents.findByIdAndUserId(documentId, userId)
                .orElseThrow(() -> ApiException.notFound("credential.not-found"));
        return files.open(document.getFileKey()).orElseThrow(() -> ApiException.notFound("credential.file.missing"));
    }

    // ---- CredentialBadges: the public API for other modules

    @Override
    @Transactional(readOnly = true)
    public List<CredentialBadge> of(UUID userId) {
        return ofAll(List.of(userId)).getOrDefault(userId, List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, List<CredentialBadge>> ofAll(Collection<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        LocalDate today = today();
        Map<UUID, List<CredentialBadge>> badges = new LinkedHashMap<>();
        documents.findByUserIdInAndStatus(userIds, DocumentStatus.VERIFIED).stream()
                .filter(document -> document.isBadge(today))
                .sorted(Comparator.comparing(SeekerDocument::getCreatedAt).reversed())
                .forEach(document -> badges.computeIfAbsent(document.getUserId(), id -> new java.util.ArrayList<>())
                        .add(document.toBadge()));
        badges.replaceAll((id, list) -> List.copyOf(list));
        return badges;
    }

    // ----

    private FileStore.StoredFile store(UUID userId, byte[] content, String originalName) {
        uploadLimit.take(userId);
        try {
            return files.store(FileKind.DOCUMENT, content, originalName);
        } catch (RuntimeException e) {
            uploadLimit.giveBack(userId);   // refused before anything was read: it doesn't count
            throw e;
        }
    }

    /** The document an earlier request with this key made; a key someone else used is refused (409). */
    private Optional<SeekerDocument> earlierUpload(UUID userId, UUID uploadKey) {
        if (uploadKey == null) return Optional.empty();
        Optional<SeekerDocument> earlier = documents.findByUploadKey(uploadKey);
        if (earlier.isPresent() && !earlier.get().getUserId().equals(userId)) {
            throw ApiException.conflict("credential.idempotency-key-used");
        }
        return earlier;
    }

    private SeekerDocument lockOwn(UUID userId, UUID documentId) {
        return documents.lockById(documentId)
                .filter(document -> document.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("credential.not-found"));
    }

    static LocalDate today() {
        return LocalDate.now(SeekerDocument.BANGLADESH);
    }
}
