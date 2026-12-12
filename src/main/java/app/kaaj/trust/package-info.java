/**
 * Trust module · feature M3-6: scam screening and moderation.
 * <p>
 * Every submitted job post is checked before it goes live ({@link app.kaaj.job.JobSubmitted}). The rule checks
 * ({@link app.kaaj.job.JobRuleChecks}: Bangla, Banglish and English patterns) decide first, during the submit itself:
 * a post that asks job seekers for money is blocked; contact details, easy-money offers and overseas jobs without a
 * recruiting licence send it to the admin queue. A post that passes the rules is published, or, when an AI key is set,
 * first read by the optional AI check in the background; Java decides from its answer (HIGH risk goes to the queue). An
 * AI check that fails follows {@code kaaj.screening.when-ai-fails} (REVIEW by default). The model never publishes or
 * blocks on its own.
 * <p>
 * Signed-in users report live posts; {@code kaaj.trust.reports-to-hold} reports take a post out of search until an admin
 * decides. Admins review flagged and reported posts in one queue and remove the post, suspend the employer (through
 * {@link app.kaaj.identity.UserAdmin}) or dismiss the case, each with a note and an audit entry. Removing a post
 * publishes {@link app.kaaj.trust.JobRemovedAsScam}, so notifications can warn the people who applied.
 * <p>
 * Other modules use only this package: the event {@link app.kaaj.trust.JobRemovedAsScam}. This module uses the job
 * module ({@link app.kaaj.job.JobModeration}), so the job module must not use this one.
 * <p>
 * MVC inside {@code internal}: Model = {@code Screening}, {@code ScamReviewer}, {@code CaseStore},
 * {@code TrustService}; View = the JSON records in {@code TrustViews}; Controller = {@code TrustController}.
 */
package app.kaaj.trust;
