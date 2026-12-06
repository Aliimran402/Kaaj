/**
 * Job module · feature M2-3: post and manage jobs.
 * <p>
 * Verified employers post a job with a title, category, number of openings, wage range (required), location, working
 * hours, shift and requirements. They can edit, pause, close or repost it, and a post closes 30 days after it was first
 * published. Posts by employers who aren't verified yet wait as drafts and are submitted by themselves when an admin
 * approves the business ({@link app.kaaj.employer.EmployerVerified}).
 * <p>
 * Other modules use only this package: {@link app.kaaj.job.JobDirectory} and {@link app.kaaj.job.JobSummary} (search
 * M2-1, applying M2-2, matching M3-1), {@link app.kaaj.job.JobStatus}, and the events {@link app.kaaj.job.JobSubmitted}
 * (scam screening, M3-6) and {@link app.kaaj.job.JobPublished} (matching and notifications). Everything in
 * {@code internal} is private to this module.
 * <p>
 * MVC inside {@code internal}: Model = {@code Job}, {@code JobRules}, {@code JobRepository}, {@code JobService};
 * View = the JSON records in {@code JobViews}; Controller = {@code EmployerJobController}, {@code PublicJobController}.
 */
package app.kaaj.job;
