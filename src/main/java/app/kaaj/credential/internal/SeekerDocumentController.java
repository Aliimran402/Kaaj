package app.kaaj.credential.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.credential.DocumentType;
import app.kaaj.credential.internal.DocumentViews.BadgeView;
import app.kaaj.credential.internal.DocumentViews.DocumentView;
import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.FileStore;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controller: a job seeker's private training certificates. Only SEEKER accounts reach /api/v1/seeker/** (SecurityConfig),
 * and every call works on the signed-in user's own documents.
 */
@RestController
@RequestMapping("/api/v1/seeker/documents")
class SeekerDocumentController {
    private final DocumentService documents;
    private final CurrentUser currentUser;

    SeekerDocumentController(DocumentService documents, CurrentUser currentUser) {
        this.documents = documents;
        this.currentUser = currentUser;
    }

    /** The person's documents, newest first. Poll it while one is PENDING: the check takes a few seconds. */
    @GetMapping
    List<DocumentView> list() {
        LocalDate today = DocumentService.today();
        return documents.list(currentUser.id()).stream().map(document -> DocumentView.of(document, today)).toList();
    }

    /** The "Verified skill" badges: verified documents that haven't expired. */
    @GetMapping("/badges")
    List<BadgeView> badges() {
        return documents.of(currentUser.id()).stream().map(BadgeView::of).toList();
    }

    /**
     * A photo (JPEG or PNG) or a PDF of up to 3 MB. 202: it is checked in the background. Send an
     * {@code Idempotency-Key} header (a UUID) so that a retry never makes a second document.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<DocumentView> upload(@RequestParam DocumentType type, @RequestParam("file") MultipartFile file,
                                        @RequestHeader(name = "Idempotency-Key", required = false) UUID uploadKey) {
        SeekerDocument document = documents.upload(currentUser.id(), type, bytes(file), file.getOriginalFilename(),
                uploadKey);
        return ResponseEntity.accepted().body(DocumentView.of(document, DocumentService.today()));
    }

    /**
     * A new photo for a document that needs a look (NEEDS_REVIEW). 202: it is checked again from the start. The same
     * {@code Idempotency-Key} again answers with the document instead of 409.
     */
    @PostMapping(path = "/{id}/retake", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<DocumentView> retake(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
                                        @RequestHeader(name = "Idempotency-Key", required = false) UUID uploadKey) {
        SeekerDocument document = documents.retake(currentUser.id(), id, bytes(file), file.getOriginalFilename(),
                uploadKey);
        return ResponseEntity.accepted().body(DocumentView.of(document, DocumentService.today()));
    }

    /** The person's own photo, while it is kept: it is deleted once the result is final. */
    @GetMapping("/{id}/file")
    ResponseEntity<byte[]> file(@PathVariable UUID id) {
        FileStore.FileContent file = documents.file(currentUser.id(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mediaType()))
                .cacheControl(CacheControl.noStore())
                .header("Content-Security-Policy",
                        "default-src 'none'; script-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:; object-src 'self'; frame-ancestors 'self'")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("document", StandardCharsets.UTF_8).build().toString())
                .body(file.bytes());
    }

    /** Removes the document, its photo and its badge. */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> remove(@PathVariable UUID id) {
        documents.remove(currentUser.id(), id);
        return ResponseEntity.noContent().build();
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the upload", e);
        }
    }
}
