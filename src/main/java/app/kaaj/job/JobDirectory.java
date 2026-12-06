package app.kaaj.job;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The job module's read API for other modules: applying (M2-2) checks {@link JobSummary#openForApplications}, and
 * search and matching show the posts with the employer's name and "Verified" badge.
 */
public interface JobDirectory {

    /** Any post, whatever its status. */
    Optional<JobSummary> findById(UUID jobId);

    /** Many at once, for a page of results: one query instead of one per post. */
    Map<UUID, JobSummary> findAllById(Collection<UUID> jobIds);
}
