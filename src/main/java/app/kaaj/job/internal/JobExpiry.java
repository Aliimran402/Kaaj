package app.kaaj.job.internal;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Closes posts 30 days after they were first published. Runs every hour by default ({@code kaaj.jobs.expiry-cron}),
 * so a post never stays open much past its 30 days; the public job page and {@code JobSummary} also treat a post as
 * closed from the moment its time is over.
 */
@Component
class JobExpiry {

    private final JobService jobs;

    JobExpiry(JobService jobs) {
        this.jobs = jobs;
    }

    @Scheduled(cron = "${kaaj.jobs.expiry-cron:0 5 * * * *}", zone = "Asia/Dhaka")
    void closeExpiredPosts() {
        jobs.closeExpired(Instant.now());
    }
}
