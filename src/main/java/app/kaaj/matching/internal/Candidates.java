package app.kaaj.matching.internal;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Model (data access): stages 1 and 2 of the match engine for "Jobs for you" (context file §10.5), in one SQL
 * statement: the live posts within the job seeker's travel radius (PostGIS {@code ST_DWithin}; remote posts always
 * pass), minus the ones they applied to, with each post's similarity to their profile (pgvector, exact) and what a job
 * card shows. The most similar come first, then the newest; posts without a vector yet come after those with one.
 * Required documents are checked in Java ({@link MatchScorer}), where the certificate must cover the required trade.
 */
@Component
class Candidates {

    /** A live post, as a card, with what the scorer needs beyond it. */
    record Candidate(JobSearch.Card card, List<String> skills, List<String> requiredDocuments, Integer minExperienceYears,
                     double employerTrust, Double similarity) {

        MatchFacts.Job facts() {
            return new MatchFacts.Job(card.id(), card.employerId(), card.occupation(), skills,
                    minExperienceYears, MatchFacts.documents(requiredDocuments), card.wageMonthlyMax(), card.shift(),
                    card.jobType(), card.remote(), null, null, card.employerVerified(), employerTrust,
                    card.publishedAt());
        }

        /** From the job seeker's home, in km; null for remote posts and without a home area. */
        Double distanceKm() {
            return card.distanceMetres() == null ? null : card.distanceMetres() / 1000.0;
        }
    }

    private final JdbcClient jdbc;

    Candidates(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param home     where distances are measured from; null without a home area (then no radius either)
     * @param radiusKm the travel radius, with {@code home}
     * @param excluded posts to leave out (already applied to)
     */
    List<Candidate> forSeeker(UUID userId, Origin home, int radiusKm, Collection<UUID> excluded, String model,
                              Instant now, int limit) {
        Map<String, Object> params = new HashMap<>();
        params.put("user", userId);
        params.put("model", model);
        params.put("now", now.atOffset(ZoneOffset.UTC));
        params.put("limit", limit);
        StringBuilder sql = new StringBuilder("""
                WITH me AS (SELECT (SELECT embedding FROM profile_embedding
                                    WHERE user_id = :user AND model = :model) AS embedding)
                """);
        if (home != null) {
            sql.append(", origin AS (SELECT CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography) AS point)\n");
            params.put("lat", home.latitude());
            params.put("lng", home.longitude());
            params.put("metres", radiusKm * 1000.0);
        }
        sql.append("SELECT ").append(SearchQuery.CARD_COLUMNS).append(",\n       ")
                .append(home != null ? "CASE WHEN j.remote THEN NULL ELSE ST_Distance(j.location, o.point) END"
                        : "CAST(NULL AS double precision)")
                .append(" AS distance_m,\n")
                .append("""
                               j.skills, j.required_documents, j.min_experience_years, e.trust_score,
                               CASE WHEN je.embedding IS NULL OR me.embedding IS NULL THEN NULL
                                    ELSE 1 - (je.embedding <=> me.embedding) END AS similarity
                        FROM job j
                        JOIN employer e ON e.id = j.employer_id
                        CROSS JOIN me
                        LEFT JOIN job_embedding je ON je.job_id = j.id AND je.model = :model
                        """);
        if (home != null) sql.append("CROSS JOIN origin o\n");
        sql.append("WHERE j.status = 'PUBLISHED' AND j.expires_at > :now\n");
        if (home != null) sql.append("  AND (j.remote OR ST_DWithin(j.location, o.point, :metres))\n");
        if (!excluded.isEmpty()) {
            sql.append("  AND j.id NOT IN (:excluded)\n");
            params.put("excluded", excluded);
        }
        sql.append("ORDER BY similarity DESC NULLS LAST, j.published_at DESC, j.id DESC\nLIMIT :limit");
        return jdbc.sql(sql.toString()).params(params).query((rs, row) -> candidate(rs)).list();
    }

    private static Candidate candidate(ResultSet rs) throws SQLException {
        return new Candidate(JobSearch.card(rs), texts(rs.getArray("skills")), texts(rs.getArray("required_documents")),
                rs.getObject("min_experience_years", Integer.class), rs.getDouble("trust_score"),
                rs.getObject("similarity", Double.class));
    }

    private static List<String> texts(Array array) throws SQLException {
        return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
    }
}
