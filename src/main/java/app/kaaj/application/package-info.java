/**
 * Application module · feature M2-2: one-click apply and tracking.
 * <p>
 * A job seeker applies to a live post with their Kaaj profile, without a CV, and follows each application on
 * "My applications": applied, viewed, shortlisted, interviewed, hired or not selected, with a timeline. They can withdraw
 * until a decision, and apply again while the post is open. The employer sees who applied to their own posts; opening
 * an application marks it viewed, and only then do they see the applicant's phone number (the M1-2 promise).
 * <p>
 * Other modules use only this package: {@link app.kaaj.application.ApplicationStatus} and the events
 * {@link app.kaaj.application.ApplicationSubmitted} and {@link app.kaaj.application.ApplicationStatusChanged}
 * (notifications, M3-3). It reads posts through {@link app.kaaj.job.JobDirectory}, profiles through
 * {@link app.kaaj.seeker.SeekerDirectory}, employers through {@link app.kaaj.employer.EmployerDirectory} and badges
 * through {@link app.kaaj.credential.CredentialBadges}.
 * <p>
 * MVC inside {@code internal}: Model = {@code JobApplication}, {@code ApplicationStep}, {@code JobApplicationRepository},
 * {@code ApplicationService}, {@code ApplicantService}; View = the JSON records in {@code ApplicationViews};
 * Controller = {@code SeekerApplicationController}, {@code EmployerApplicationController}.
 */
package app.kaaj.application;
