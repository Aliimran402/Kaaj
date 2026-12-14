package app.kaaj.job.internal;

import java.util.UUID;

import app.kaaj.job.internal.JobViews.PublicJobView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: one live post as job seekers and visitors see it ({@code GET /api/v1/jobs/{id}}, open to everyone in
 * SecurityConfig). Drafts, paused, closed and expired posts answer 404. Job search (M2-1) links its results here.
 */
@RestController
class PublicJobController {

    private final JobService jobs;

    PublicJobController(JobService jobs) {
        this.jobs = jobs;
    }

    @GetMapping("/api/v1/jobs/{id}")
    PublicJobView one(@PathVariable UUID id) {
        JobService.PublicPost post = jobs.getPublic(id);
        return PublicJobView.of(post.job(), post.state(), jobs.employer(post.job().getEmployerId()).orElse(null));
    }
}
