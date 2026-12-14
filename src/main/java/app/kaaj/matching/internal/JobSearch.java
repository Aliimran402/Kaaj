package app.kaaj.matching.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.Cursor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Model: runs the SQL of {@link SearchQuery} with {@link JdbcClient} and turns the rows into job cards. Spatial SQL
 * stays here, out of JPA. Matching (M3-1) will reuse {@link #find} with its own filters, the distance one above all.
 */
@Component
class JobSearch {

    /**
     * What a search result or a saved job shows on its card. {@code distanceMetres} is null without a point to measure
     * from and for remote posts. {@code occupation} is a Taxonomy code.
     */
    record Card(UUID id, String titleBn, String titleEn, String occupation, UUID employerId, String employerName,
                boolean employerVerified, Integer wageMin, Integer wageMax, WagePeriod wagePeriod,
                Integer wageMonthlyMax, String areaName, boolean remote, Double distanceMetres, JobType jobType,
                WorkShift shift, String hours, int openings, Instant publishedAt, LocalDate deadline) {

        /** Where the page after this card starts, in this sort. */
        SearchCursor cursor(SearchSort sort) {
            return switch (sort) {
                case NEWEST -> SearchCursor.newest(publishedAt, id);
                case NEAREST -> SearchCursor.nearest(distanceMetres == null ? Double.POSITIVE_INFINITY : distanceMetres, id);
                case WAGE -> SearchCursor.wage(wageMonthlyMax == null ? 0 : wageMonthlyMax, id);
            };
        }
    }

    /** Whether a saved post can be applied to now; a PAUSED one may come back, a CLOSED one won't. */
    enum SavedState { OPEN, PAUSED, CLOSED }

    /** {@code viewable}: the public job page shows the post (live, paused or closed; not held for review or blocked). */
    record Saved(Card card, Instant savedAt, SavedState state, boolean viewable) {}

    private final JdbcClient jdbc;
    private final double similarity;

    JobSearch(JdbcClient jdbc, @Value("${kaaj.search.similarity:0.5}") double similarity) {
        this.jdbc = jdbc;
        this.similarity = similarity;
    }

    /** One page of results: at most {@code limit} cards after {@code after} (null for the first page). */
    List<Card> find(SearchFilters filters, SearchSort sort, SearchCursor after, Instant now, int limit) {
        SearchQuery.Sql sql = SearchQuery.page(filters, sort, after, now, similarity, limit);
        return jdbc.sql(sql.text()).params(sql.params()).query((rs, row) -> card(rs)).list();
    }

    /** How many posts the filters find. */
    long count(SearchFilters filters, Instant now) {
        SearchQuery.Sql sql = SearchQuery.count(filters, now, similarity);
        return jdbc.sql(sql.text()).params(sql.params()).query(Long.class).single();
    }

    /** One page of a job seeker's saved jobs, the most recently saved first, closed ones included. */
    List<Saved> saved(UUID userId, Cursor after, Instant now, int limit) {
        SearchQuery.Sql sql = SearchQuery.saved(userId, after, now, limit);
        return jdbc.sql(sql.text()).params(sql.params())
                .query((rs, row) -> new Saved(card(rs), instant(rs, "saved_at"),
                        SavedState.valueOf(rs.getString("state")), rs.getBoolean("viewable")))
                .list();
    }

    /** A card from a row with the columns of {@link SearchQuery#CARD_COLUMNS} and {@code distance_m}. */
    static Card card(ResultSet rs) throws SQLException {
        return new Card(
                rs.getObject("id", UUID.class),
                rs.getString("title_bn"),
                rs.getString("title_en"),
                rs.getString("occupation_code"),
                rs.getObject("employer_id", UUID.class),
                rs.getString("employer_name"),
                rs.getBoolean("employer_verified"),
                rs.getObject("wage_min", Integer.class),
                rs.getObject("wage_max", Integer.class),
                value(WagePeriod.class, rs.getString("wage_period")),
                rs.getObject("wage_monthly_max", Integer.class),
                rs.getString("area_name"),
                rs.getBoolean("remote"),
                rs.getObject("distance_m", Double.class),
                value(JobType.class, rs.getString("job_type")),
                value(WorkShift.class, rs.getString("shift")),
                rs.getString("hours"),
                rs.getInt("openings"),
                instant(rs, "published_at"),
                rs.getObject("deadline", LocalDate.class));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime at = rs.getObject(column, OffsetDateTime.class);
        return at == null ? null : at.toInstant();
    }

    private static <E extends Enum<E>> E value(Class<E> type, String name) {
        return name == null ? null : Enum.valueOf(type, name);
    }
}
