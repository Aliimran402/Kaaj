package app.kaaj.job.internal;

import java.util.Map;
import java.util.UUID;

import app.kaaj.employer.EmployerSummary;
import app.kaaj.identity.CurrentUser;
import app.kaaj.job.JobStatus;
import app.kaaj.job.internal.JobViews.ActionRequest;
import app.kaaj.job.internal.JobViews.DeadlineRequest;
import app.kaaj.job.internal.JobViews.JobInput;
import app.kaaj.job.internal.JobViews.JobView;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.CursorPage;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: the employer's own job posts. Only EMPLOYER accounts reach /api/v1/employer/** (SecurityConfig), and the
 * service makes sure each employer sees and changes only their own posts.
 */
@RestController
@RequestMapping("/api/v1/employer/jobs")
class EmployerJobController {

    private final JobService jobs;
    private final CurrentUser currentUser;

    EmployerJobController(JobService jobs, CurrentUser currentUser) {
        this.jobs = jobs;
        this.currentUser = currentUser;
    }

    /** "My jobs": newest first; optionally one status ({@code ?status=PUBLISHED}) and a title search ({@code ?q=}). */
    @GetMapping
    CursorPage<JobView> list(@RequestParam(required = false) JobStatus status,
                             @RequestParam(required = false) String q,
                             @RequestParam(required = false) String cursor,
                             @RequestParam(defaultValue = "20") int size) {
        UUID user = currentUser.id();
        EmployerSummary employer = jobs.employerOf(user);
        return jobs.list(user, status, q, cursor, size).map(job -> JobView.of(job, employer));
    }

    /** How many posts are in each status, for the tabs. */
    @GetMapping("/counts")
    Map<JobStatus, Long> counts() {
        return jobs.counts(currentUser.id());
    }

    @GetMapping("/{id}")
    JobView one(@PathVariable UUID id) {
        UUID user = currentUser.id();
        return JobView.of(jobs.get(user, id), jobs.employerOf(user));
    }

    /**
     * Saves a new post; {@code ?submit=true} also publishes it (or keeps it waiting for verification). Send an
     * {@code Idempotency-Key} header (a UUID) so that a retry never creates a second post.
     */
    @PostMapping
    ResponseEntity<JobView> create(@Valid @RequestBody JobInput body,
                                   @RequestParam(defaultValue = "false") boolean submit,
                                   @RequestHeader(name = "Idempotency-Key", required = false) UUID idempotencyKey) {
        UUID user = currentUser.id();
        Job job = jobs.create(user, body.toDetails(), submit, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(JobView.of(job, jobs.employerOf(user)));
    }

    /** Edits a post. A draft can be published at the same time ({@code ?submit=true}). */
    @PutMapping("/{id}")
    JobView update(@PathVariable UUID id, @Valid @RequestBody JobInput body,
                   @RequestParam(defaultValue = "false") boolean submit) {
        UUID user = currentUser.id();
        return JobView.of(jobs.update(user, id, body.toDetails(), submit), jobs.employerOf(user));
    }

    /** Submit, pause, resume, close or repost. A repost answers with the new draft. */
    @PatchMapping("/{id}")
    JobView act(@PathVariable UUID id, @RequestBody ActionRequest body) {
        if (body == null || body.action() == null) throw ApiException.badRequest("job.action.required");
        UUID user = currentUser.id();
        return JobView.of(jobs.act(user, id, body.action()), jobs.employerOf(user));
    }

    /**
     * Sets, changes or removes the closing date (the last day to apply) of a draft, live or paused post. A live post then
     * closes at the end of that day; without a date, 30 days after it was first published.
     */
    @PutMapping("/{id}/deadline")
    JobView deadline(@PathVariable UUID id, @RequestBody(required = false) DeadlineRequest body) {
        UUID user = currentUser.id();
        Job job = jobs.changeDeadline(user, id, body == null ? null : body.deadline());
        return JobView.of(job, jobs.employerOf(user));
    }

    /** Deletes a draft; anything that was ever submitted is closed instead. */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable UUID id) {
        jobs.deleteDraft(currentUser.id(), id);
        return ResponseEntity.noContent().build();
    }
}
