package app.kaaj.credential.internal;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.credential.internal.DocumentViews.AdminDocumentView;
import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.FileStore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller: the admin's quick look at job seekers' documents the rules couldn't verify. Only ADMIN accounts reach
 * /api/v1/admin/**.
 */
@RestController
@RequestMapping("/api/v1/admin/documents")
class AdminDocumentController {

    enum Decision { VERIFIED, REJECTED }

    /**
     * {@code note}: required for REJECTED (the job seeker sees it), an optional comment for VERIFIED. {@code codes} and
     * {@code expiresOn}: what the document proves and its last valid day, when the admin corrects what Gemini read.
     */
    record DecisionRequest(@NotNull Decision decision, @Size(max = 500) String note,
                           @Size(max = 10) List<@NotBlank @Size(max = 60) String> codes, LocalDate expiresOn) {}

    private final DocumentReviewService reviews;
    private final CurrentUser currentUser;

    AdminDocumentController(DocumentReviewService reviews, CurrentUser currentUser) {
        this.reviews = reviews;
        this.currentUser = currentUser;
    }

    /** ?status=NEEDS_REVIEW (default) or any other status; then ?cursor= from the previous page's nextCursor. */
    @GetMapping
    CursorPage<AdminDocumentView> queue(@RequestParam(defaultValue = "NEEDS_REVIEW") DocumentStatus status,
                                        @RequestParam(required = false) String cursor,
                                        @RequestParam(defaultValue = "20") int size) {
        return reviews.queue(status, cursor, size).map(AdminDocumentView::of);
    }

    /** How many documents are in each status, for the tab labels. */
    @GetMapping("/counts")
    Map<DocumentStatus, Long> counts() {
        return reviews.counts();
    }

    @GetMapping("/{id}")
    AdminDocumentView one(@PathVariable UUID id) {
        return AdminDocumentView.of(reviews.get(id));
    }

    /** The photo or PDF, while it is kept: it is deleted once the result is final. */
    @GetMapping("/{id}/file")
    ResponseEntity<byte[]> file(@PathVariable UUID id) {
        FileStore.FileContent file = reviews.file(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mediaType()))
                .cacheControl(CacheControl.noStore())
                .header("Content-Security-Policy",
                        "default-src 'none'; script-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:; object-src 'self'; frame-ancestors 'self'")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("document", StandardCharsets.UTF_8).build().toString())
                .body(file.bytes());
    }

    @PostMapping("/{id}/decision")
    AdminDocumentView decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest body) {
        UUID adminId = currentUser.id();
        return AdminDocumentView.of(switch (body.decision()) {
            case VERIFIED -> reviews.approve(adminId, id, body.codes(), body.expiresOn(), body.note());
            case REJECTED -> reviews.reject(adminId, id, body.note());
        });
    }
}
