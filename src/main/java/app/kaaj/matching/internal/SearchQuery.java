package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.AreaNames;
import app.kaaj.shared.Cursor;

/**
 * Model: the SQL of job search and of the saved-jobs list, with bound parameters only: what people type never becomes
 * SQL. A page of results ({@link #page}) and the number of results ({@link #count}) share one WHERE clause, so they
 * always apply the same filters.
 * <ul>
 *   <li>Only live posts: published, and their time not over ({@code expires_at}), even before the hourly job closes
 *       them.
 *   <li>Keywords: each word must be in the Bangla or English title or in the area name (any letter case), be spelled
 *       nearly like a word of a title ({@code pg_trgm} {@code word_similarity}, for words of {@link #FUZZY_FROM}
 *       letters or more), or point at the post's occupation in the taxonomy ({@link Keywords}). Titles and areas are
 *       compared in NFC, like the search words.
 *   <li>Distance: {@code ST_DWithin} on the posts' {@code location} (a PostGIS point made from their latitude and
 *       longitude, V240); remote posts always pass. {@code ST_Distance} gives the metres shown on the card.
 *   <li>Wage: compare monthly amounts, using the advertised minimum for a guaranteed floor and maximum otherwise.
 *   <li>Order and pages: each sort ends with the post id, and the next page starts after the last result's pair
 *       ({@link SearchCursor}).
 * </ul>
 */
final class SearchQuery {

    /** A statement and its parameters, for {@code jdbc.sql(text).params(params)}. */
    record Sql(String text, Map<String, Object> params) {}

    /** Shorter words only match as they are written: trigrams of "car" find "Cashier". */
    static final int FUZZY_FROM = 4;

    /** The columns of a job card ({@link JobSearch.Card}); "Jobs for you" (M3-1, {@link Candidates}) reads them too. */
    static final String CARD_COLUMNS = """
            j.id, j.title_bn, j.title_en, j.occupation_code, j.job_type, j.shift, j.hours, j.openings,
                   j.wage_min, j.wage_max, j.wage_period, j.wage_monthly_max, j.area_name, j.remote, j.published_at,
                   j.deadline, e.id AS employer_id, e.name AS employer_name,
                   e.verification_status = 'VERIFIED' AS employer_verified""";

    /** Remote posts have no distance: they sort after every post with one. */
    private static final String NEAREST_KEY = "COALESCE(d.metres, CAST('Infinity' AS double precision))";
    private static final String WAGE_KEY = "COALESCE(j.wage_monthly_max, 0)";

    private final SearchFilters filters;
    private final double similarity;
    private final Map<String, Object> params = new HashMap<>();

    private SearchQuery(SearchFilters filters, Instant now, double similarity) {
        this.filters = filters;
        this.similarity = similarity;
        params.put("now", at(now));
    }

    /** One page of results: at most {@code limit}, after {@code after} (null for the first page). */
    static Sql page(SearchFilters filters, SearchSort sort, SearchCursor after, Instant now, double similarity,
                    int limit) {
        if (sort == SearchSort.NEAREST && filters.origin() == null) {
            throw new IllegalArgumentException("sorting by distance needs a point");
        }
        if (after != null && after.sort() != sort) throw new IllegalArgumentException("a cursor of another sort");
        SearchQuery query = new SearchQuery(filters, now, similarity);
        boolean located = filters.origin() != null;
        StringBuilder sql = new StringBuilder(query.with())
                .append("SELECT ").append(CARD_COLUMNS).append(",\n       ")
                .append(located ? "d.metres" : "CAST(NULL AS double precision)").append(" AS distance_m\n")
                .append("FROM job j\nJOIN employer e ON e.id = j.employer_id\n")
                .append(query.joins());
        if (located) {
            sql.append("CROSS JOIN LATERAL (SELECT CASE WHEN j.remote THEN NULL ")
                    .append("ELSE ST_Distance(j.location, o.point) END AS metres) d\n");
        }
        sql.append("WHERE ").append(query.where());
        if (after != null) sql.append("\n  AND ").append(query.keyset(after));
        sql.append("\nORDER BY ").append(order(sort)).append("\nLIMIT :limit");
        query.params.put("limit", limit);
        return new Sql(sql.toString(), Map.copyOf(query.params));
    }

    /** How many posts the filters find, on all pages together. */
    static Sql count(SearchFilters filters, Instant now, double similarity) {
        SearchQuery query = new SearchQuery(filters, now, similarity);
        String sql = query.with() + "SELECT count(*)\nFROM job j\n" + query.joins() + "WHERE " + query.where();
        return new Sql(sql, Map.copyOf(query.params));
    }

    /**
     * One page of a job seeker's saved jobs, the most recently saved first, whatever the posts' status now: OPEN,
     * PAUSED (paused by the employer or held for review, so it may come back) or CLOSED (closed, expired or blocked).
     * {@code viewable}: the public job page shows the post (the rule of M2-3's {@code Job.publicState}: published once,
     * and now live, paused or closed); a post held for review or blocked isn't shown, so its card doesn't link.
     */
    static Sql saved(UUID userId, Cursor after, Instant now, int limit) {
        Map<String, Object> params = new HashMap<>();
        params.put("user", userId);
        params.put("now", at(now));
        params.put("limit", limit);
        String keyset = "";
        if (after != null) {
            keyset = "\n  AND (s.saved_at, s.job_id) < (:afterAt, :afterId)";
            params.put("afterAt", at(after.at()));
            params.put("afterId", after.id());
        }
        String sql = """
                SELECT %s,
                       CAST(NULL AS double precision) AS distance_m, s.saved_at,
                       CASE WHEN j.status = 'PUBLISHED' AND j.expires_at > :now THEN 'OPEN'
                            WHEN j.status IN ('PAUSED', 'IN_REVIEW') AND j.expires_at > :now THEN 'PAUSED'
                            ELSE 'CLOSED' END AS state,
                       (j.published_at IS NOT NULL AND j.status IN ('PUBLISHED', 'PAUSED', 'CLOSED')) AS viewable
                FROM saved_job s
                JOIN job j ON j.id = s.job_id
                JOIN employer e ON e.id = j.employer_id
                WHERE s.user_id = :user%s
                ORDER BY s.saved_at DESC, s.job_id DESC
                LIMIT :limit""".formatted(CARD_COLUMNS, keyset);
        return new Sql(sql, Map.copyOf(params));
    }

    // ---------------------------------------------------------------- the parts

    /** The point distances are measured from, as a PostGIS geography (longitude first). */
    private String with() {
        if (filters.origin() == null) return "";
        params.put("lat", filters.origin().latitude());
        params.put("lng", filters.origin().longitude());
        return "WITH origin AS (SELECT CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography) AS point)\n";
    }

    private String joins() {
        StringBuilder sql = new StringBuilder();
        if (filters.origin() != null) sql.append("CROSS JOIN origin o\n");
        if (!filters.keywords().isEmpty()) {
            sql.append("CROSS JOIN LATERAL (SELECT normalize(j.title_bn, NFC) AS title_bn, ")
                    .append("normalize(j.title_en, NFC) AS title_en, ")
                    .append("normalize(COALESCE(j.area_name, ''), NFC) AS area) t\n");
        }
        return sql.toString();
    }

    private String where() {
        List<String> conditions = new ArrayList<>();
        conditions.add("j.status = 'PUBLISHED' AND j.expires_at > :now");
        if (filters.occupation() != null) {
            conditions.add("j.occupation_code = :occupation");
            params.put("occupation", filters.occupation());
        }
        if (filters.area() != null && !filters.area().isBlank()) {
            List<String> places = new ArrayList<>();
            for (String name : AreaNames.aliases(filters.area())) {
                String key = "area" + places.size();
                String area = "translate(normalize(j.area_name, NFC), '০১২৩৪৫৬৭৮৯', '0123456789')";
                // Match a complete sector number: Mirpur 1 must not include Mirpur 10.
                if (name.matches("[\\p{L}\\p{M} ]+ [0-9]{1,2}")) {
                    places.add(area + " ~* :" + key);
                    params.put(key, name + "([^0-9]|$)");
                } else {
                    places.add(area + " ILIKE :" + key);
                    params.put(key, "%" + escapeLike(name) + "%");
                }
            }
            conditions.add("(" + String.join(" OR ", places) + ")");
        }
        if (filters.radiusKm() != null) {
            conditions.add("(j.remote OR ST_DWithin(j.location, o.point, :radius))");
            params.put("radius", filters.radiusKm() * 1000.0);
        }
        if (filters.wageMonthlyMin() != null) {
            conditions.add(filters.guaranteed()
                    ? "(CASE WHEN j.wage_period = 'DAILY' THEN j.wage_min * " + WagePeriod.WORKING_DAYS + " ELSE j.wage_min END) >= :wage"
                    : "j.wage_monthly_max >= :wage");
            params.put("wage", filters.wageMonthlyMin());
        }
        if (filters.jobType() != null) {
            conditions.add("j.job_type = :jobType");
            params.put("jobType", filters.jobType().name());
        }
        if (filters.shift() == WorkShift.FLEXIBLE) {
            conditions.add("j.shift = 'FLEXIBLE'");
        } else if (filters.shift() != null) {
            conditions.add("j.shift IN (:shift, 'FLEXIBLE')");
            params.put("shift", filters.shift().name());
        }
        List<Keywords.Word> words = filters.keywords().words();
        for (int i = 0; i < words.size(); i++) conditions.add(matches(words.get(i), i));
        return String.join("\n  AND ", conditions);
    }

    /** One search word: in a title or the area, nearly a word of a title, or the post's occupation. */
    private String matches(Keywords.Word word, int i) {
        List<String> any = new ArrayList<>();
        params.put("like" + i, "%" + escapeLike(word.text()) + "%");
        any.add("t.title_bn ILIKE :like" + i);
        any.add("t.title_en ILIKE :like" + i);
        any.add("t.area ILIKE :like" + i);
        if (word.text().codePointCount(0, word.text().length()) >= FUZZY_FROM) {
            params.put("word" + i, word.text());
            params.put("similarity", similarity);
            any.add("word_similarity(:word" + i + ", t.title_bn) >= :similarity");
            any.add("word_similarity(:word" + i + ", t.title_en) >= :similarity");
        }
        if (!word.occupations().isEmpty()) {
            params.put("occupations" + i, word.occupations());
            any.add("j.occupation_code IN (:occupations" + i + ")");
        }
        return "(" + String.join("\n       OR ", any) + ")";
    }

    /** The results after the cursor's pair, in the cursor's sort. */
    private String keyset(SearchCursor after) {
        params.put("afterId", after.id());
        return switch (after.sort()) {
            case NEWEST -> {
                params.put("after", at(after.publishedAt()));
                yield "(j.published_at, j.id) < (:after, :afterId)";
            }
            case NEAREST -> {
                params.put("after", after.metres());
                yield "(" + NEAREST_KEY + ", j.id) > (:after, :afterId)";
            }
            case WAGE -> {
                params.put("after", after.wage());
                yield "(" + WAGE_KEY + ", j.id) < (:after, :afterId)";
            }
        };
    }

    private static String order(SearchSort sort) {
        return switch (sort) {
            case NEWEST -> "j.published_at DESC, j.id DESC";
            case NEAREST -> NEAREST_KEY + ", j.id";
            case WAGE -> WAGE_KEY + " DESC, j.id DESC";
        };
    }

    /** LIKE treats % and _ as wildcards and \ as the escape character: a search word means only itself. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
