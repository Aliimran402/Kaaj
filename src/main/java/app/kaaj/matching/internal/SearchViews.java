package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.CursorPage;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** View: the query string and the JSON shapes of job search and saved jobs. */
final class SearchViews {

    private SearchViews() {}

    /**
     * {@code GET /api/v1/jobs?q=&occupation=&area=&lat=&lng=&radiusKm=&wageMin=&wagePeriod=&guaranteed=&type=&shift=&sort=&cursor=}.
     * Every parameter is optional; Bean Validation checks the ranges ({@code error.validation}), the service the rest.
     */
    record SearchRequest(
            String q,                                              // cut to Keywords.MAX_TEXT, never refused
            @Size(max = 60) String occupation,                     // a Taxonomy code
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng,
            @Min(1) @Max(SearchService.MAX_RADIUS_KM) Integer radiusKm,
            @Min(1) @Max(SearchService.MAX_WAGE) Integer wageMin,  // in taka, per wagePeriod (MONTHLY when left out)
            WagePeriod wagePeriod,
            JobType type,
            WorkShift shift,
            SearchSort sort,                                       // NEWEST when left out
            @Size(max = 200) String cursor,
            @Size(max = 120) String area,
            Boolean guaranteed) {

        SearchService.Criteria toCriteria() {
            return new SearchService.Criteria(q, occupation, lat, lng, radiusKm, wageMin, wagePeriod, type, shift, sort,
                    cursor, area, Boolean.TRUE.equals(guaranteed));
        }
    }

    /** The employer on a card: the name and the "Verified" badge (M1-3). Never the contact details. */
    record EmployerBadge(UUID id, String name, boolean verified) {}

    /**
     * A job card. {@code wageMonthlyMax} is the highest wage as a monthly amount (a day's wage × 26); {@code distanceKm}
     * is rounded to 100 m, and null without a point and for remote posts. {@code occupation} is a Taxonomy code.
     */
    record JobCardView(
            UUID id, String titleBn, String titleEn, String occupation, EmployerBadge employer,
            Integer wageMin, Integer wageMax, WagePeriod wagePeriod, Integer wageMonthlyMax,
            String areaName, boolean remote, Double distanceKm, JobType jobType, WorkShift shift, String hours,
            int openings, Instant publishedAt, LocalDate deadline) {

        static JobCardView of(JobSearch.Card card) {
            Double km = card.distanceMetres() == null ? null : Math.round(card.distanceMetres() / 100.0) / 10.0;
            return new JobCardView(card.id(), card.titleBn(), card.titleEn(), card.occupation(),
                    new EmployerBadge(card.employerId(), card.employerName(), card.employerVerified()),
                    card.wageMin(), card.wageMax(), card.wagePeriod(), card.wageMonthlyMax(), card.areaName(),
                    card.remote(), km, card.jobType(), card.shift(), card.hours(), card.openings(), card.publishedAt(),
                    card.deadline());
        }
    }

    /** The point distances were measured from: the map's, or the job seeker's home area (with its name). */
    record OriginView(double latitude, double longitude, Origin.Source source, String area) {
        static OriginView of(Origin origin) {
            return origin == null ? null
                    : new OriginView(origin.latitude(), origin.longitude(), origin.source(), origin.area());
        }
    }

    /**
     * A page of results. {@code nextCursor} is null on the last page; {@code total} (all pages together) only comes
     * with the first page; {@code origin} is null when the results have no distances.
     */
    record SearchResultView(List<JobCardView> items, String nextCursor, Long total, OriginView origin) {
        static SearchResultView of(SearchService.Result result) {
            return new SearchResultView(result.items().stream().map(JobCardView::of).toList(), result.nextCursor(),
                    result.total(), OriginView.of(result.origin()));
        }
    }

    /**
     * A saved job: the card, when it was saved, whether the post is OPEN, PAUSED or CLOSED now, and whether its public
     * page can be opened ({@code viewable}: false while it is held for review or after it was blocked).
     */
    record SavedJobView(JobCardView job, Instant savedAt, JobSearch.SavedState state, boolean viewable) {
        static CursorPage<SavedJobView> page(CursorPage<JobSearch.Saved> page) {
            return page.map(saved -> new SavedJobView(JobCardView.of(saved.card()), saved.savedAt(), saved.state(),
                    saved.viewable()));
        }
    }

    /** The ids of all the job seeker's saved posts, the most recently saved first. */
    record SavedIdsView(List<UUID> jobIds) {}
}
