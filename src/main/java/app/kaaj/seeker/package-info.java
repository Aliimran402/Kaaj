/**
 * Seeker module · feature M1-2: job seeker profile.
 * <p>
 * A job seeker creates and edits one profile: name, phone, photo, home area, languages, occupations (codes from the
 * shared {@link app.kaaj.shared.Taxonomy}), skills, years of experience, past jobs, education, and what work they
 * want (area, expected wage, job type, shifts). A completeness meter tells them which fields are still missing.
 * <p>
 * Other modules use only this package: {@link app.kaaj.seeker.SeekerDirectory} and {@link app.kaaj.seeker.SeekerSummary}
 * (which has no phone number), the enums, and the event {@link app.kaaj.seeker.ProfileUpdated} (published on every
 * save; matching, M3-1, embeds the profile again). Everything in {@code internal} is private to this module.
 * <p>
 * MVC inside {@code internal}: Model = {@code SeekerProfile}, {@code Experience}, {@code Completeness},
 * {@code SeekerProfileRepository}, {@code SeekerProfileService}; View = the JSON records in {@code SeekerViews};
 * Controller = {@code SeekerProfileController}.
 */
package app.kaaj.seeker;
