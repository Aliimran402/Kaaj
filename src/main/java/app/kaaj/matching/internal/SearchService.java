package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import app.kaaj.job.JobDirectory;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.Taxonomy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: job search and saved jobs, with their rules.
 * <ul>
 *   <li>Search: everyone, {@code kaaj.search.per-minute} times a minute ({@link SearchLimit}); 20 results a page. The
 *       distance is measured from the point the person picked on the map or, for a signed-in job seeker who sent none,
 *       from the home area of their profile. A distance limit or sorting by distance without either is refused.
 *   <li>The lowest pay is given with its period and compared as a monthly amount ({@link WagePeriod#monthly}).
 *   <li>Saved jobs: job seekers only (SecurityConfig), live posts only, at most {@code kaaj.search.max-saved} each.
 *       Saving twice or removing a job that isn't saved changes nothing.
 * </ul>
 */
@Service
@Transactional(readOnly = true)
class SearchService {

    static final int PAGE_SIZE = 20;
    static final int MAX_RADIUS_KM = 100;
    static final int MAX_WAGE = 10_000_000;

    /** A search as the person asked for it; everything is optional. */
    record Criteria(String q, String occupation, Double latitude, Double longitude, Integer radiusKm, Integer wageMin,
                    WagePeriod wagePeriod, JobType jobType, WorkShift shift, SearchSort sort, String cursor,
                    String area, boolean guaranteed) {}

    /** A page of results; {@code total} counts the results on all pages, and only comes with the first page. */
    record Result(List<JobSearch.Card> items, String nextCursor, Long total, Origin origin) {}

    private final JobSearch jobSearch;
    private final SavedJobRepository savedJobs;
    private final JobDirectory jobs;
    private final SeekerDirectory seekers;
    private final Taxonomy taxonomy;
    private final SearchLimit limit;
    private final int maxSaved;

    SearchService(JobSearch jobSearch, SavedJobRepository savedJobs, JobDirectory jobs, SeekerDirectory seekers,
                  Taxonomy taxonomy, SearchLimit limit, @Value("${kaaj.search.max-saved:200}") int maxSaved) {
        this.jobSearch = jobSearch;
        this.savedJobs = savedJobs;
        this.jobs = jobs;
        this.seekers = seekers;
        this.taxonomy = taxonomy;
        this.limit = limit;
        this.maxSaved = maxSaved;
    }

    // ---------------------------------------------------------------- search

    /**
     * One page of search results.
     *
     * @param seekerId the signed-in job seeker, whose home area is the point when the search has none; null otherwise
     * @param limitKey who is searching, for the rate limit: "user:…" or "ip:…"
     */
    Result search(Criteria criteria, UUID seekerId, String limitKey) {
        limit.take(limitKey);
        SearchFilters filters = filters(criteria, seekerId);
        SearchSort sort = criteria.sort() == null ? SearchSort.NEWEST : criteria.sort();
        if (sort == SearchSort.NEAREST && filters.origin() == null) throw ApiException.badRequest("search.location.needed");
        SearchCursor after = blank(criteria.cursor()) ? null : SearchCursor.decode(criteria.cursor(), sort);

        Instant now = now();
        List<JobSearch.Card> cards = jobSearch.find(filters, sort, after, now, PAGE_SIZE + 1);
        String next = null;
        if (cards.size() > PAGE_SIZE) {
            cards = cards.subList(0, PAGE_SIZE);
            next = cards.getLast().cursor(sort).encode();
        }
        Long total = null;
        if (after == null) total = next == null ? cards.size() : jobSearch.count(filters, now);
        return new Result(List.copyOf(cards), next, total, filters.origin());
    }

    private SearchFilters filters(Criteria criteria, UUID seekerId) {
        if ((criteria.latitude() == null) != (criteria.longitude() == null)) {
            throw ApiException.badRequest("search.location.incomplete");
        }
        String occupation = blank(criteria.occupation()) ? null : criteria.occupation().strip();
        if (occupation != null && taxonomy.occupation(occupation).isEmpty()) {
            throw ApiException.badRequest("search.occupation.unknown", occupation);
        }
        Origin origin = criteria.latitude() != null
                ? Origin.map(criteria.latitude(), criteria.longitude())
                : homeOf(seekerId);
        if (criteria.radiusKm() != null && origin == null) throw ApiException.badRequest("search.location.needed");
        Integer wage = null;
        if (criteria.wageMin() != null) {
            WagePeriod period = criteria.wagePeriod() == null ? WagePeriod.MONTHLY : criteria.wagePeriod();
            wage = period.monthly(criteria.wageMin());
        }
        return new SearchFilters(Keywords.parse(criteria.q(), taxonomy), occupation, origin, criteria.radiusKm(), wage,
                criteria.jobType(), criteria.shift(), criteria.area(), criteria.guaranteed());
    }

    /** The home area on a job seeker's profile, if they have one with a map point. */
    private Origin homeOf(UUID seekerId) {
        if (seekerId == null) return null;
        return seekers.findByOwner(seekerId)
                .filter(profile -> profile.homeLatitude() != null && profile.homeLongitude() != null)
                .map(profile -> Origin.home(profile.homeLatitude(), profile.homeLongitude(), profile.homeArea()))
                .orElse(null);
    }

    // ---------------------------------------------------------------- saved jobs

    /** Saves a live post for the job seeker; 404 {@code job.not-found} for any other post. */
    @Transactional
    void save(UUID userId, UUID jobId) {
        Instant now = now();
        jobs.findById(jobId).filter(job -> job.openForApplications(now))
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
        SavedJob.Key key = new SavedJob.Key(userId, jobId);
        if (savedJobs.existsById(key)) return;
        if (savedJobs.countByIdUserId(userId) >= maxSaved) throw ApiException.conflict("search.saved.too-many", maxSaved);
        savedJobs.save(SavedJob.of(key, now));
    }

    @Transactional
    void unsave(UUID userId, UUID jobId) {
        savedJobs.deleteById(new SavedJob.Key(userId, jobId));
    }

    /** The ids of all the job seeker's saved posts, so every card and job page can show whether it is saved. */
    List<UUID> savedIds(UUID userId) {
        return savedJobs.findJobIds(userId);
    }

    /** The job seeker's saved jobs, 20 a page, the most recently saved first; closed posts are marked, not left out. */
    CursorPage<JobSearch.Saved> savedJobs(UUID userId, String cursor) {
        Cursor after = blank(cursor) ? null : Cursor.decode(cursor);
        List<JobSearch.Saved> rows = jobSearch.saved(userId, after, now(), PAGE_SIZE + 1);
        if (rows.size() <= PAGE_SIZE) return new CursorPage<>(rows, null);
        List<JobSearch.Saved> page = rows.subList(0, PAGE_SIZE);
        JobSearch.Saved last = page.getLast();
        return new CursorPage<>(List.copyOf(page), new Cursor(last.savedAt(), last.card().id()).encode());
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    /** Microseconds, like PostgreSQL's timestamptz, so a time read back from the database is the same instant. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
