/**
 * Matching module · features M2-1 (job search and filters, saved jobs), M3-1 (AI job matching with reasons, "Jobs for
 * you") and M3-2 (ranked applicants for employers).
 * <p>
 * M2-1: guests and job seekers search live posts by keyword in Bangla, Banglish or English: the titles with
 * {@code pg_trgm}, which tolerates spelling mistakes, and the occupation names of the shared
 * {@link app.kaaj.shared.Taxonomy}, so "draiver", "ড্রাইভার" and "driver" all find the driver posts. They filter by
 * category, distance (PostGIS, from a point on the map or the job seeker's home area), lowest pay (compared as a
 * monthly amount), job type and shift, and sort by newest, nearest or highest wage, 20 results at a time with a cursor.
 * Job seekers save posts and find them again in a list that marks the ones that have closed.
 * <p>
 * M3-1: every profile and every live post gets a 1024-number vector from Gemini ({@code gemini-embedding-2}), built
 * from the same recipe for both (occupation, skills, documents, shift and job type, in Bangla and English), stored in
 * pgvector ({@code profile_embedding}, {@code job_embedding}) with the model's name and a hash of the text, so only a
 * change is sent again. Listeners refresh a vector after commit ({@link app.kaaj.seeker.ProfileUpdated},
 * {@link app.kaaj.job.JobPublished}, the credential events); a sweep catches up every five minutes. The feed ranks a
 * job seeker's live posts in stages: hard filters in SQL (live, within the travel radius or remote, not applied to;
 * posts that ask for a document the person hasn't verified are left out and counted), the cosine similarity, the
 * weighted score of {@code MatchScorer} (skills 0.30, similarity 0.20, distance 0.15, wage 0.15, experience 0.08, shift
 * 0.07, employer trust 0.05), then a boost for new posts and at most three posts of one employer in the top ten. Each
 * post comes with reason codes ({@code NEAR_HOME}, {@code CERTIFICATE_OK}, ...) that the web app turns into Bangla or
 * English. Without an API key the vectors are skipped and the order comes from the facts alone. When a post's first
 * vector is saved, the best-matching job seekers nearby are recorded in {@code match_notice} (at most three a day each)
 * and {@link app.kaaj.matching.NewMatchesFound} is published for M3-4's notifications.
 * <p>
 * M3-2: the same engine scores each applicant of an employer's post when the list opens: the score, the reasons, the
 * post's skills the person has and the gaps (a missing document or skill, less experience, too far, a wage above the
 * offer, another shift). Ranking orders the list and never hides anyone; a withdrawn application shows only its name.
 * Opening an application and the decisions (shortlist, interview with a day, time and place, hire, decline) stay with
 * the application module through {@link app.kaaj.application.Hiring} and its own endpoints, so its rules always hold.
 * <p>
 * Public API: the event {@link app.kaaj.matching.NewMatchesFound}. The module reads posts, profiles and employers with
 * its own SQL on the {@code job}, {@code employer} and {@code seeker_profile} tables (for the vector search), and uses
 * {@link app.kaaj.job.JobDirectory}, {@link app.kaaj.job.JobModeration}, {@link app.kaaj.seeker.SeekerDirectory},
 * {@link app.kaaj.credential.CredentialBadges}, {@link app.kaaj.employer.EmployerDirectory},
 * {@link app.kaaj.application.Hiring} and the taxonomy.
 * <p>
 * MVC inside {@code internal}: Model = {@code Keywords}, {@code SearchFilters}, {@code SearchCursor},
 * {@code SearchQuery}, {@code JobSearch}, {@code SavedJob}, {@code SavedJobRepository}, {@code SearchLimit},
 * {@code SearchService} (M2-1); {@code Embedder}, {@code GeminiEmbedder}, {@code EmbeddingText},
 * {@code EmbeddingStore}, {@code Embeddings}, {@code EmbeddingListeners}, {@code EmbeddingSweep}, {@code Vectors},
 * {@code TaxonomyTerms}, {@code MatchSettings}, {@code MatchFacts}, {@code MatchScorer}, {@code Ranking},
 * {@code Candidates}, {@code MatchPreferences}, {@code FeedCache}, {@code Feed}, {@code NewMatches},
 * {@code MatchNotices}, {@code ApplicantRanker} (M3-1, M3-2); View = the JSON records in {@code SearchViews} and
 * {@code MatchViews}; Controller = {@code JobSearchController}, {@code SavedJobController},
 * {@code RecommendationController}, {@code RankedApplicantController}.
 */
package app.kaaj.matching;
