package app.kaaj.application.internal;

import java.util.Map;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.internal.ApplicationViews.MyApplicationView;
import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.CursorPage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller: the signed-in job seeker's applications. Only SEEKER accounts reach /api/v1/seeker/** (SecurityConfig),
 * and each one only ever sees and changes their own (someone else's application answers 404).
 */
@RestController
@RequestMapping("/api/v1/seeker/applications")
class SeekerApplicationController {

    record ApplyRequest(@NotNull UUID jobId) {}

    private final ApplicationService applications;
    private final CurrentUser currentUser;

    SeekerApplicationController(ApplicationService applications, CurrentUser currentUser) {
        this.applications = applications;
        this.currentUser = currentUser;
    }

    /** "My applications": ?group=ALL (default), ACTIVE, HIRED, NOT_SELECTED or WITHDRAWN; the latest first. */
    @GetMapping
    CursorPage<MyApplicationView> mine(@RequestParam(defaultValue = "ALL") ApplicationService.Group group,
                                       @RequestParam(required = false) String cursor) {
        ApplicationService.Page page = applications.mine(currentUser.id(), group, cursor);
        return page.applications().map(a -> MyApplicationView.of(a, page.jobs().get(a.getJobId())));
    }

    /** How many applications are in each status, for the tabs. */
    @GetMapping("/counts")
    Map<ApplicationStatus, Long> counts() {
        return applications.counts(currentUser.id());
    }

    @GetMapping("/{id}")
    MyApplicationView one(@PathVariable UUID id) {
        ApplicationService.Applied found = applications.one(currentUser.id(), id);
        return MyApplicationView.of(found.application(), found.job());
    }

    /** The application to one post, for the job page; 404 application.not-found when there is none. */
    @GetMapping("/job/{jobId}")
    MyApplicationView forJob(@PathVariable UUID jobId) {
        return applications.forJob(currentUser.id(), jobId)
                .map(found -> MyApplicationView.of(found.application(), found.job()))
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
    }

    /** One-click apply: 201 for a new application, 200 when it already existed (or was applied to again). */
    @PostMapping
    ResponseEntity<MyApplicationView> apply(@Valid @RequestBody ApplyRequest body) {
        ApplicationService.Applied applied = applications.apply(currentUser.id(), body.jobId());
        return ResponseEntity.status(applied.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(MyApplicationView.of(applied.application(), applied.job()));
    }

    @PostMapping("/{id}/withdraw")
    MyApplicationView withdraw(@PathVariable UUID id) {
        ApplicationService.Applied withdrawn = applications.withdraw(currentUser.id(), id);
        return MyApplicationView.of(withdrawn.application(), withdrawn.job());
    }
}
