package app.kaaj.application.internal;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.internal.ApplicationViews.ApplicantDetailView;
import app.kaaj.application.internal.ApplicationViews.ApplicantView;
import app.kaaj.application.internal.ApplicationViews.JobCountView;
import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.CursorPage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

/**
 * Controller: the applicants of the signed-in employer's own posts. Only EMPLOYER accounts reach /api/v1/employer/**
 * (SecurityConfig); another employer's post or application answers 404.
 */
@RestController
@RequestMapping("/api/v1/employer")
class EmployerApplicationController {

    /**
     * SHORTLISTED, INTERVIEWED, HIRED or NOT_SELECTED, and an optional note the job seeker sees. INTERVIEWED needs
     * {@code interview}: the date ("2026-12-20"), the time in Bangladesh ("10:30") and the place (M3-2).
     */
    record DecisionRequest(@NotNull ApplicationStatus status, @Size(max = JobApplication.MAX_NOTE) String note,
                           InterviewRequest interview) {}

    /** The interview's details as typed; {@link Interview#checked} checks them. */
    record InterviewRequest(LocalDate date, LocalTime time, String place) {
        Interview toInterview() {
            return new Interview(date, time, place);
        }
    }

    private final ApplicantService applicants;
    private final CurrentUser currentUser;

    EmployerApplicationController(ApplicantService applicants, CurrentUser currentUser) {
        this.applicants = applicants;
        this.currentUser = currentUser;
    }

    /** A post's applicants, earliest first; ?status= (repeatable) keeps only those statuses. */
    @GetMapping("/jobs/{jobId}/applications")
    CursorPage<ApplicantView> list(@PathVariable UUID jobId,
                                   @RequestParam(required = false) List<ApplicationStatus> status,
                                   @RequestParam(required = false) String cursor) {
        Set<ApplicationStatus> wanted = status == null || status.isEmpty()
                ? EnumSet.allOf(ApplicationStatus.class) : EnumSet.copyOf(status);
        return applicants.applicants(currentUser.id(), jobId, wanted, cursor).map(ApplicantView::of);
    }

    /** How many of the post's applications are in each status, for the tabs and the post's page. */
    @GetMapping("/jobs/{jobId}/applications/counts")
    Map<ApplicationStatus, Long> counts(@PathVariable UUID jobId) {
        return applicants.counts(currentUser.id(), jobId);
    }

    /** Opens an application: a new one becomes VIEWED, and the response has the applicant's phone number. */
    @GetMapping("/applications/{id}")
    ApplicantDetailView open(@PathVariable UUID id) {
        return ApplicantDetailView.of(applicants.open(currentUser.id(), id));
    }

    @PostMapping("/applications/{id}/status")
    ApplicantDetailView decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest body) {
        Interview interview = body.interview() == null ? null : body.interview().toInterview();
        return ApplicantDetailView.of(applicants.decide(currentUser.id(), id, body.status(), body.note(), interview));
    }

    /** "My jobs" (M3-2): for each post with applications, how many applied and how many aren't opened yet. */
    @GetMapping("/applications/counts-by-job")
    List<JobCountView> countsByJob() {
        return applicants.countsByJob(currentUser.id()).stream().map(JobCountView::of).toList();
    }
}
