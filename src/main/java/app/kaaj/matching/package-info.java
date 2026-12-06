/**
 * Matching module · feature M2-1: job search and filters, and saved jobs. AI job matching (M3-1) and ranked applicants
 * (M3-2) come to this module later and reuse the search's filters, the distance one above all.
 * <p>
 * Guests and job seekers search live posts by keyword in Bangla, Banglish or English: the titles with {@code pg_trgm},
 * which tolerates spelling mistakes, and the occupation names of the shared {@link app.kaaj.shared.Taxonomy}, so
 * "draiver", "ড্রাইভার" and "driver" all find the driver posts. They filter by category, distance (PostGIS, from a point
 * on the map or the job seeker's home area), lowest pay (compared as a monthly amount), job type and shift, and sort by
 * newest, nearest or highest wage, 20 results at a time with a cursor. Job seekers save posts and find them again in a
 * list that marks the ones that have closed.
 * <p>
 * No other module uses this one yet, so it has no public API. It reads posts with its own SQL on the {@code job} and
 * {@code employer} tables, and uses {@link app.kaaj.job.JobDirectory}, {@link app.kaaj.seeker.SeekerDirectory} and the
 * taxonomy.
 * <p>
 * MVC inside {@code internal}: Model = {@code Keywords}, {@code SearchFilters}, {@code SearchCursor},
 * {@code SearchQuery}, {@code JobSearch}, {@code SavedJob}, {@code SavedJobRepository}, {@code SearchLimit},
 * {@code SearchService}; View = the JSON records in {@code SearchViews}; Controller = {@code JobSearchController},
 * {@code SavedJobController}.
 */
package app.kaaj.matching;
