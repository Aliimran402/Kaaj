/**
 * Application module · feature M2-2: one-click apply and tracking.
 * <p>
 * A job seeker applies to a live post with their Kaaj profile, without a CV, and follows each application on
 * "My applications": applied, viewed, shortlisted, interviewed, hired or not selected, with a timeline. They can withdraw
 * until a decision, and apply again while the post is open. The employer sees who applied to their own posts; opening
 * an application marks it viewed, and only then do they see the applicant's phone number (the M1-2 promise).
 * <p>
 * Since M3-2 (Imran) an interview needs a date, a time and a place, shown on the job seeker's timeline, and "My jobs"
 * gets each post's applicant count ({@code GET /api/v1/employer/applications/counts-by-job}).
 * <p>
 * Other modules use only this package: {@link app.kaaj.application.ApplicationStatus}, the events
 * {@link app.kaaj.application.ApplicationSubmitted} and {@link app.kaaj.application.ApplicationStatusChanged}
 * (notifications, M3-3), and {@link app.kaaj.application.Hiring}, which reads applications as
 * {@link app.kaaj.application.ApplicationSummary} (the matching module ranks applicants with it, M3-2, and leaves posts
 * already applied to out of "Jobs for you", M3-1). It reads posts through {@link app.kaaj.job.JobDirectory}, profiles through
 * {@link app.kaaj.seeker.SeekerDirectory}, employers through {@link app.kaaj.employer.EmployerDirectory} and badges
 * through {@link app.kaaj.credential.CredentialBadges}.
 * <p>
 * MVC inside {@code internal}: Model = {@code JobApplication}, {@code ApplicationStep}, {@code Interview},
 * {@code JobApplicationRepository}, {@code ApplicationService}, {@code ApplicantService}, {@code HiringService};
 * View = the JSON records in {@code ApplicationViews};
 * Controller = {@code SeekerApplicationController}, {@code EmployerApplicationController}.
 */
package app.kaaj.application;
