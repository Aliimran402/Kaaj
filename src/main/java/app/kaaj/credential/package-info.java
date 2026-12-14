/**
 * Credential module · feature M1-1: skill certification and document verification.
 * <p>
 * Job seekers add certificates issued by private vocational and training providers by taking a photo. Gemini reads the
 * photo into a {@code CredentialReading}; plain Java rules then decide: the name matches the profile, the document
 * hasn't expired, the number has the right format and every field was read clearly. A pass is verified at once;
 * a recognized out-of-scope document is rejected; other uncertain readings wait for an admin. A verified document gives the
 * "Verified skill" badge until it expires; a daily job sends the 30-day reminder and removes expired badges.
 * The photo is deleted once the result is final; the fields read from it stay.
 * <p>
 * Other modules use only this package: {@link app.kaaj.credential.CredentialBadges} (the badges of one or many job
 * seekers, for the profile page, applicant lists and matching) and the events {@link app.kaaj.credential.CredentialVerified},
 * {@link app.kaaj.credential.CredentialExpiring}, {@link app.kaaj.credential.CredentialExpired} and
 * {@link app.kaaj.credential.CredentialRemoved}. Everything in {@code internal} is private to this module.
 * <p>
 * This module reads job seekers' names through {@link app.kaaj.seeker.SeekerDirectory}, so the seeker module must not
 * use this one (Spring Modulith refuses the cycle): other modules read badges through {@code CredentialBadges}.
 * <p>
 * MVC inside {@code internal}: Model = {@code SeekerDocument}, {@code SeekerDocumentRepository}, the rules
 * ({@code CredentialVerifier}, {@code NameMatcher}, {@code NumberFormats}, {@code LicenceCategories},
 * {@code TradeMatcher}), the services and the background jobs; View = the JSON records in {@code DocumentViews};
 * Controller = {@code SeekerDocumentController}, {@code AdminDocumentController}.
 */
package app.kaaj.credential;
