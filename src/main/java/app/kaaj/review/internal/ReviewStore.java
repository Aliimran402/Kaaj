package app.kaaj.review.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.review.internal.ReviewViews.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReviewStore {
    // A private draft of a business must never become a public profile.
    private static final String PUBLIC_BUSINESS = """
            JOIN app_user owner ON owner.id = e.owner_id AND owner.status = 'ACTIVE'
            WHERE (e.verification_status = 'VERIFIED' OR EXISTS (
                SELECT 1 FROM job j WHERE j.employer_id = e.id AND j.published_at IS NOT NULL
                AND j.status IN ('PUBLISHED', 'PAUSED', 'CLOSED')))
            """;
    private static final String VISIBLE = """
            FROM business_review r JOIN app_user author ON author.id = r.seeker_id AND author.status = 'ACTIVE'
            """;

    private final JdbcClient jdbc;

    ReviewStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Business> business(UUID id) {
        return jdbc.sql("""
                SELECT e.id, e.name, e.kind, e.verification_status = 'VERIFIED' AS verified,
                       e.created_at, e.verified_at FROM employer e
                """ + PUBLIC_BUSINESS + " AND e.id = ?").param(id).query(Business.class).optional();
    }

    List<Opening> openings(UUID id) {
        return jdbc.sql("""
                SELECT id, title_bn, title_en FROM job
                WHERE employer_id = ? AND status = 'PUBLISHED' AND expires_at > now()
                ORDER BY published_at DESC, id DESC LIMIT 3
                """).param(id).query(Opening.class).list();
    }

    List<Recent> latest() {
        return jdbc.sql("""
                SELECT r.id, r.rating, r.comment, r.updated_at, e.id AS business_id, e.name
                """ + VISIBLE + " JOIN employer e ON e.id = r.employer_id " + PUBLIC_BUSINESS + """
                ORDER BY r.updated_at DESC, r.id DESC LIMIT 6
                """).query(Recent.class).list();
    }

    Rating rating(UUID business) {
        return jdbc.sql("SELECT count(*) AS total, coalesce(avg(r.rating), 0) AS average " + VISIBLE
                + " WHERE r.employer_id = ?").param(business).query(Rating.class).single();
    }

    List<Review> reviews(UUID business, long offset, int limit) {
        return jdbc.sql("SELECT r.id, r.rating, r.comment, r.updated_at " + VISIBLE + """
                WHERE r.employer_id = ? ORDER BY r.updated_at DESC, r.id DESC LIMIT ? OFFSET ?
                """).params(business, limit, offset).query(Review.class).list();
    }

    boolean hired(UUID business, UUID seeker) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM job_application a JOIN job j ON j.id = a.job_id
                    WHERE j.employer_id = ? AND a.seeker_id = ? AND a.status = 'HIRED')
                """).params(business, seeker).query(Boolean.class).single();
    }

    Optional<Review> own(UUID business, UUID seeker) {
        return jdbc.sql("""
                SELECT id, rating, comment, updated_at FROM business_review WHERE employer_id = ? AND seeker_id = ?
                """).params(business, seeker).query(Review.class).optional();
    }

    void save(UUID business, UUID seeker, int rating, String comment) {
        jdbc.sql("""
                INSERT INTO business_review (employer_id, seeker_id, rating, comment) VALUES (?, ?, ?, ?)
                ON CONFLICT (employer_id, seeker_id) DO UPDATE
                SET rating = excluded.rating, comment = excluded.comment, updated_at = now()
                """).params(business, seeker, rating, comment).update();
    }

    void delete(UUID business, UUID seeker) {
        jdbc.sql("DELETE FROM business_review WHERE employer_id = ? AND seeker_id = ?")
                .params(business, seeker).update();
    }
}
