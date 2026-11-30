package app.kaaj.credential.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import app.kaaj.credential.CredentialVerified;
import app.kaaj.credential.DocumentType;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.FileStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Model: the background check of an upload. Gemini reads the photo, {@link CredentialVerifier} decides, the result is
 * saved and, when the document is verified, {@link CredentialVerified} is published. It runs after the upload's
 * commit, on its own thread, in three steps, so no database connection is held while the AI reads (seconds):
 * claim the document (short transaction), read it (no transaction), save the decision (short transaction). A retake or
 * a removal during the read wins: the late result is dropped.
 * <p>
 * Events are kept in memory only (no event publication table yet), so {@link #sweep} picks up uploads whose check
 * never ran or died half-way, for example because the server restarted.
 */
@Component
class DocumentChecker {
    private static final Logger log = LoggerFactory.getLogger(DocumentChecker.class);

    /** A check that started this long ago and never finished is started again. */
    static final Duration STALE = Duration.ofMinutes(10);
    /** An upload that waited this long without a check started is picked up by the sweep. */
    static final Duration QUIET = Duration.ofMinutes(2);

    private final SeekerDocumentRepository documents;
    private final FileStore files;
    private final CredentialReader reader;
    private final CredentialVerifier verifier;
    private final SeekerDirectory seekers;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;

    DocumentChecker(SeekerDocumentRepository documents, FileStore files, CredentialReader reader,
                    CredentialVerifier verifier, SeekerDirectory seekers, ApplicationEventPublisher events,
                    PlatformTransactionManager transactions) {
        this.documents = documents;
        this.files = files;
        this.reader = reader;
        this.verifier = verifier;
        this.seekers = seekers;
        this.events = events;
        this.transaction = new TransactionTemplate(transactions);
    }

    /** After the upload's commit, on another thread; no transaction of its own (see the class comment). */
    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void on(DocumentUploaded event) {
        check(event.documentId());
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "${kaaj.credentials.sweep-every:PT5M}")
    void sweep() {
        Instant now = Instant.now();
        for (UUID id : documents.findUnchecked(now.minus(QUIET), now.minus(STALE), PageRequest.of(0, 20))) {
            check(id);
        }
    }

    void check(UUID documentId) {
        try {
            run(documentId);
        } catch (RuntimeException e) {
            // The document stays PENDING with its claim; the sweep tries again once the claim is stale.
            log.error("Checking document {} failed", documentId, e);
        }
    }

    private void run(UUID documentId) {
        Claim claim = transaction.execute(status -> documents.lockById(documentId)
                .filter(document -> document.claim(Instant.now(), STALE))
                .map(document -> new Claim(document.getUserId(), document.getType(), document.getFileKey()))
                .orElse(null));
        if (claim == null) return;   // removed, already checked, or another check is running

        CredentialReading reading = files.open(claim.fileKey())
                .flatMap(file -> reader.read(claim.type(), file.bytes(), file.mediaType()))
                .orElse(null);
        String profileName = seekers.findByOwner(claim.userId()).map(SeekerSummary::fullName).orElse(null);

        transaction.executeWithoutResult(status -> documents.lockById(documentId)
                .filter(document -> document.getStatus() == DocumentStatus.PENDING
                        && Objects.equals(document.getFileKey(), claim.fileKey()))
                .ifPresent(document -> save(document, claim, reading, profileName)));
    }

    private void save(SeekerDocument document, Claim claim, CredentialReading reading, String profileName) {
        CredentialVerifier.Decision decision = reading == null
                ? CredentialVerifier.Decision.unreadable()
                : verifier.decide(reading, new CredentialVerifier.Context(claim.type(), profileName,
                        DocumentService.today(), number -> documents.existsByStatusAndTypeAndDocNumberAndUserIdNot(
                                DocumentStatus.VERIFIED, claim.type(), number, claim.userId())));
        Instant now = Instant.now();
        String finished = document.recordCheck(reading, decision, now);
        FileCleanup.afterTransaction(files, null, finished);
        if (decision.status() == DocumentStatus.VERIFIED) {
            events.publishEvent(new CredentialVerified(claim.userId(), document.getId(), document.getCodes(),
                    document.getExpiresOn(), now));
        }
        log.info("Document {} checked: {} {}", document.getId(), decision.status(), decision.reasons());
    }

    private record Claim(UUID userId, DocumentType type, String fileKey) {}
}
