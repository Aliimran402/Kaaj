package app.kaaj.matching.internal;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.identity.CurrentUser;
import app.kaaj.matching.internal.MatchViews.ApplicantMatchView;
import app.kaaj.matching.internal.MatchViews.RankedApplicantsView;
import app.kaaj.shared.ApiException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: ranked applicants (M3-2) of the signed-in employer's own posts. Only EMPLOYER accounts reach
 * /api/v1/employer/** (SecurityConfig); another employer's post or application answers 404. Opening an application
 * (it becomes VIEWED) and the decisions stay with the application module ({@code /api/v1/employer/applications/{id}}
 * and {@code …/status}), so its rules always hold.
 */
@RestController
@RequestMapping("/api/v1/employer")
class RankedApplicantController {
    private final ApplicantRanker ranker;
    private final CurrentUser currentUser;

    RankedApplicantController(ApplicantRanker ranker, CurrentUser currentUser) {
        this.ranker = ranker;
        this.currentUser = currentUser;
    }

    /**
     * {@code GET /api/v1/employer/jobs/{jobId}/applicants?sort=match|applied&status=&cursor=}: everyone who applied,
     * best match first (or earliest first), 20 a page, with score, reasons and gaps; {@code status} (repeatable) keeps
     * only those statuses.
     */
    @GetMapping("/jobs/{jobId}/applicants")
    RankedApplicantsView applicants(@PathVariable UUID jobId, @RequestParam(required = false) String sort,
                                    @RequestParam(required = false) List<ApplicationStatus> status,
                                    @RequestParam(required = false) String cursor) {
        ApplicantRanker.Sort order = sort(sort);
        Set<ApplicationStatus> wanted = status == null || status.isEmpty()
                ? EnumSet.allOf(ApplicationStatus.class) : EnumSet.copyOf(status);
        return RankedApplicantsView.of(ranker.rank(currentUser.id(), jobId, order, wanted, cursor), order);
    }

    /** One applicant's score, reasons and gaps, for the applicant page. Doesn't mark the application viewed. */
    @GetMapping("/applications/{id}/match")
    ApplicantMatchView match(@PathVariable UUID id) {
        return ApplicantMatchView.of(ranker.one(currentUser.id(), id));
    }

    private static ApplicantRanker.Sort sort(String value) {
        if (value == null || value.isBlank()) return ApplicantRanker.Sort.MATCH;
        try {
            return ApplicantRanker.Sort.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("matching.sort.invalid");
        }
    }
}
