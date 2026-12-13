package app.kaaj.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The application module's public API for reading applications: the matching module ranks a post's applicants with it
 * (M3-2) and leaves posts already applied to out of "Jobs for you" (M3-1). It only reads: status changes go through the
 * application module's own endpoints, so the rules of {@link ApplicationStatus} always hold.
 * <p>
 * The employer methods check ownership the same way the applicant pages do: another employer's post or application
 * answers 404, as if it didn't exist.
 */
public interface Hiring {

    /**
     * Every application to the post, in any status, withdrawn ones included.
     *
     * @throws app.kaaj.shared.ApiException 404 {@code job.not-found} unless it is the employer's own post
     */
    List<ApplicationSummary> applicationsForJob(UUID employerUserId, UUID jobId);

    /**
     * One application to one of the employer's own posts. Reading it here doesn't mark it viewed.
     *
     * @throws app.kaaj.shared.ApiException 404 {@code application.not-found} otherwise
     */
    ApplicationSummary applicationForEmployer(UUID employerUserId, UUID applicationId);

    /**
     * One of the job seeker's own applications (chat, M3-4: the job seeker's side of a conversation).
     *
     * @throws app.kaaj.shared.ApiException 404 {@code application.not-found} otherwise
     */
    ApplicationSummary applicationForSeeker(UUID seekerUserId, UUID applicationId);

    /** The posts the job seeker has applied to, withdrawn applications included. */
    Set<UUID> jobsAppliedTo(UUID seekerUserId);
}
