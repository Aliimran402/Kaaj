package app.kaaj.job.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.employer.EmployerSummary;
import app.kaaj.identity.CurrentUser;
import app.kaaj.job.internal.JobViews.JobInput;
import app.kaaj.job.internal.JobViews.JobView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Development generator. Use the signed-in employer and the regular submission rules for the entire batch. */
@Profile("dev")
@RestController
class DemoJobController {
    record Batch(@NotNull @Size(min = 20, max = 20) List<@NotNull @Valid JobInput> jobs) {}

    private final CurrentUser currentUser;
    private final JobService jobs;
    private final DemoJobService generator;

    DemoJobController(CurrentUser currentUser, JobService jobs, DemoJobService generator) {
        this.currentUser = currentUser;
        this.jobs = jobs;
        this.generator = generator;
    }

    @PostMapping("/api/v1/employer/jobs/demo-batch")
    @ResponseStatus(HttpStatus.CREATED)
    List<JobView> submit(@Valid @RequestBody Batch batch) {
        UUID user = currentUser.id();
        EmployerSummary employer = jobs.employerOf(user);
        List<Job.Details> posts = batch.jobs().stream().map(input -> input.toDetails()).toList();
        return generator.submit(user, posts).stream().map(job -> JobView.of(job, employer)).toList();
    }
}
