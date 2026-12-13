package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.kaaj.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The performance target of context file §20 for "Jobs for you": under 500 ms at the 95th percentile with about 1,000
 * live posts. Generates 1,000 posts around Dhaka with random vectors, gives a job seeker a profile and a vector, and
 * times the first page (always ranked afresh: the SQL, the similarity of every candidate and the scoring). The rows are
 * removed afterwards. Needs Docker Desktop running.
 */
@SpringBootTest
@Import({TestDatabase.class, FakeEmbedder.Config.class})
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false",
        "kaaj.matching.sweep-delay=PT1H"
})
class FeedTimingTests {
    static final int POSTS = 1_000;
    static final int RUNS = 40;
    static final long TARGET_MILLIS = 500;

    @Autowired JdbcClient jdbc;
    @Autowired Feed feed;
    @Autowired FeedCache cache;

    @Test
    void theFeedStaysUnderHalfASecondWithAThousandPosts() {
        UUID owner = user("EMPLOYER");
        UUID employer = jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, 'Timing Ltd', 'SME') RETURNING id")
                .param("owner", owner).query(UUID.class).single();
        UUID seeker = user("SEEKER");
        try {
            assertThat(generatePosts(employer)).isEqualTo(POSTS);
            jdbc.sql("""
                    INSERT INTO seeker_profile (owner_id, full_name, phone, home_area, home_latitude, home_longitude,
                                                primary_occupation, skills, experience_years, expected_wage_min,
                                                wage_period, shifts)
                    VALUES (:owner, 'Timing Person', '01712345678', 'Mirpur 10', 23.8069, 90.3687, 'driver',
                            '{"Light vehicle driving"}', 4, 15000, 'MONTHLY', '{DAY}')""")
                    .param("owner", seeker).update();
            jdbc.sql("""
                    INSERT INTO profile_embedding (user_id, model, text_hash, embedding)
                    SELECT :owner, :model, 'timing', CAST(ARRAY(SELECT random() - 0.5 FROM generate_series(1, 1024)) AS halfvec)""")
                    .param("owner", seeker).param("model", FakeEmbedder.MODEL).update();
            jdbc.sql("ANALYZE job").update();
            jdbc.sql("ANALYZE job_embedding").update();

            for (int i = 0; i < 5; i++) feed.page(seeker, null);   // warm up: plans, caches, JIT
            List<Long> millis = new ArrayList<>();
            int items = 0;
            for (int i = 0; i < RUNS; i++) {
                cache.forget(seeker);
                long start = System.nanoTime();
                Feed.Page page = feed.page(seeker, null);
                millis.add((System.nanoTime() - start) / 1_000_000);
                items = page.items().size();
            }
            millis.sort(null);
            long p95 = millis.get((int) Math.ceil(millis.size() * 0.95) - 1);
            System.out.printf("\"Jobs for you\" with %d live posts: %d rankings, p95 %d ms, slowest %d ms (target %d ms)%n",
                    POSTS, millis.size(), p95, millis.getLast(), TARGET_MILLIS);
            assertThat(items).isEqualTo(Feed.PAGE_SIZE);
            assertThat(p95).as("95th percentile in ms").isLessThan(TARGET_MILLIS);
        } finally {
            jdbc.sql("DELETE FROM job WHERE employer_id = :employer").param("employer", employer).update();
            jdbc.sql("DELETE FROM employer WHERE id = :employer").param("employer", employer).update();
            jdbc.sql("DELETE FROM seeker_profile WHERE owner_id = :owner").param("owner", seeker).update();
            jdbc.sql("DELETE FROM app_user WHERE id IN (:ids)").param("ids", List.of(owner, seeker)).update();
        }
    }

    private UUID user(String role) {
        return jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, 'not-used', :role) RETURNING id""")
                .param("email", "timing-" + UUID.randomUUID() + "@test.kaaj").param("role", role)
                .query(UUID.class).single();
    }

    /** 1,000 live posts of ten kinds around Dhaka (within about 15 km of Mirpur 10), each with a random vector. */
    private int generatePosts(UUID employer) {
        int posts = jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         job_type, shift, hours, wage_min, wage_max, wage_period, wage_monthly_max,
                                         latitude, longitude, area_name, skills, min_experience_years, status,
                                         published_at, expires_at)
                        SELECT :employer, 'কাজ ' || i, 'Work ' || i, 'কাজের বিবরণ', 'About the work',
                               (ARRAY['driver', 'pickup-driver', 'car-driver', 'security-guard', 'sewing-operator',
                                      'electrician', 'mason', 'cook', 'delivery-rider', 'cashier'])[1 + i % 10],
                               (ARRAY['FULL_TIME', 'PART_TIME', 'TEMPORARY'])[1 + i % 3],
                               (ARRAY['DAY', 'NIGHT', 'FLEXIBLE'])[1 + (i / 3) % 3],
                               '08:00-17:00', 8000 + (i % 20) * 500, 10000 + (i % 20) * 700, 'MONTHLY',
                               10000 + (i % 20) * 700,
                               23.74 + (i % 37) * 0.004, 90.32 + (i % 41) * 0.003, 'Dhaka',
                               CASE WHEN i % 2 = 0 THEN '{"Light vehicle driving"}'::text[] ELSE '{}'::text[] END,
                               i % 5, 'PUBLISHED', now() - make_interval(mins => i),
                               now() - make_interval(mins => i) + interval '30 days'
                        FROM generate_series(1, :posts) AS i""")
                .param("employer", employer).param("posts", POSTS).update();
        jdbc.sql("""
                INSERT INTO job_embedding (job_id, model, text_hash, embedding)
                SELECT j.id, :model, 'timing',
                       CAST(ARRAY(SELECT random() - 0.5 + 0 * length(j.id::text) FROM generate_series(1, 1024)) AS halfvec)
                FROM job j WHERE j.employer_id = :employer""")
                .param("employer", employer).param("model", FakeEmbedder.MODEL).update();
        return posts;
    }
}
