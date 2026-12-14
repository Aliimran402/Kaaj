package app.kaaj.job;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Decisions on posts, for scam screening and moderation (the {@code trust} module, M3-6). Screening reads a submitted
 * post with {@link #content}, runs {@link JobRuleChecks} and the optional AI check, and then publishes, holds or blocks
 * it. Moderators use the same methods from the case queue. With {@code kaaj.jobs.auto-publish=true} (only without the
 * trust module) the job module publishes every submitted post itself.
 * <p>
 * Each method locks the post and does nothing when the post is no longer in a status it applies to, so a late screening
 * result never undoes the employer's own close or a moderator's decision.
 */
public interface JobModeration {

    /** Why a post is in review or blocked (the job's {@code status_reason}); the employer sees it in plain words. */
    String SCREENING = "SCREENING";                  // the automatic check is still running
    String SCREENING_REVIEW = "SCREENING_REVIEW";    // an admin looks before it goes live
    String SCREENING_BLOCKED = "SCREENING_BLOCKED";  // it asks job seekers for money
    String REPORTED = "REPORTED";                    // reports took it out of search until an admin decides
    String REMOVED = "REMOVED";                      // an admin removed it as a scam
    String EMPLOYER_SUSPENDED = "EMPLOYER_SUSPENDED"; // an admin suspended the employer: offline until reactivated

    Optional<JobContent> content(UUID jobId);

    /** Publishes a post that is in review (or closes it if its time is over). Nothing for other statuses. */
    void publish(UUID jobId);

    /**
     * Keeps a post out of search until a decision: a post in review stays there with this reason; a published or paused
     * post goes back to review. Nothing for other statuses.
     */
    void hold(UUID jobId, String reason);

    /** Blocks a post that is in review, published or paused, with a reason the employer sees. */
    void block(UUID jobId, String reason);

    /**
     * Undoes a screening block after a moderator dismissed the case: the post goes live again (or closes, if its time is
     * over). Nothing unless the post is blocked.
     */
    void restore(UUID jobId);

    /** Posts whose automatic check ({@link #SCREENING}) started before {@code before} and never finished, oldest first. */
    List<UUID> waitingForScreening(Instant before, int limit);
}
