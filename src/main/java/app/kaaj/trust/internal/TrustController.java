package app.kaaj.trust.internal;

import java.util.Map;
import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.CursorPage;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: the trust API (M3-6). Roles come from the paths in SecurityConfig: {@code /api/v1/reports} any signed-in
 * user; {@code /api/v1/admin/cases/**} admins; {@code /api/v1/employer/jobs/{id}/screening} employers.
 */
@RestController
class TrustController {

    private final TrustService trust;
    private final CurrentUser currentUser;

    TrustController(TrustService trust, CurrentUser currentUser) {
        this.trust = trust;
        this.currentUser = currentUser;
    }

    /**
     * Report a live post: {@code {"subjectType": "JOB", "subjectId": "…", "reason": "ASKED_FOR_MONEY", "details": "…"}}.
     * 409 {@code report.duplicate} for a second report of the same post; 429 {@code report.limit} over the daily limit.
     */
    @PostMapping("/api/v1/reports")
    @ResponseStatus(HttpStatus.CREATED)
    TrustViews.ReportReceived report(@RequestBody(required = false) TrustViews.ReportRequest body) {
        trust.report(currentUser.id(), body);
        return new TrustViews.ReportReceived(true);
    }

    /** The moderation queue: {@code OPEN} (most reported, then oldest, first), {@code REMOVED} or {@code DISMISSED}. */
    @GetMapping("/api/v1/admin/cases")
    CursorPage<TrustViews.CaseSummary> cases(@RequestParam(defaultValue = "OPEN") String status,
                                             @RequestParam(required = false) String cursor) {
        return trust.list(status, cursor);
    }

    /** Cases per status, for the tabs. */
    @GetMapping("/api/v1/admin/cases/counts")
    Map<String, Long> counts() {
        return trust.counts();
    }

    @GetMapping("/api/v1/admin/cases/{id}")
    TrustViews.CaseDetail one(@PathVariable UUID id) {
        return trust.detail(id);
    }

    /** {@code {"decision": "REMOVE_POST" | "SUSPEND_EMPLOYER" | "DISMISS", "note": "…"}}. 409 {@code case.closed}. */
    @PostMapping("/api/v1/admin/cases/{id}/decision")
    TrustViews.CaseDetail decide(@PathVariable UUID id, @RequestBody(required = false) TrustViews.DecisionRequest body) {
        return trust.decide(id, currentUser.id(), body);
    }

    /** For the employer: why their post is in review or blocked. */
    @GetMapping("/api/v1/employer/jobs/{id}/screening")
    TrustViews.ScreeningView screening(@PathVariable UUID id) {
        return trust.screening(currentUser.id(), id);
    }
}
