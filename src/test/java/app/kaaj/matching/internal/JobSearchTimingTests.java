package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.TestDatabase;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.Taxonomy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The performance target of context file §20 for search: under 500 ms at the 95th percentile with about 1,000 posts.
 * Generates 1,000 live posts around Dhaka and Gazipur, times typical searches through {@link SearchService} (filters,
 * keywords, distance, the query and the count), and writes the {@code EXPLAIN ANALYZE} of the heaviest one to
 * {@code target/search-explain.txt}. The posts are removed afterwards. Needs Docker Desktop running.
 */
@SpringBootTest
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class JobSearchTimingTests {
    static final int POSTS = 1_000;
    static final int RUNS = 20;
    static final long TARGET_MILLIS = 500;
    static final Path EXPLAIN = Path.of("target/search-explain.txt");

    @Autowired JdbcClient jdbc;
    @Autowired SearchService search;
    @Autowired Taxonomy taxonomy;

    @Test
    void searchStaysUnderHalfASecondWithAThousandPosts() throws IOException {
        UUID owner = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, 'not-used', 'EMPLOYER') RETURNING id""")
                .param("email", "timing-" + UUID.randomUUID() + "@test.kaaj").query(UUID.class).single();
        UUID employer = jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, 'Timing Ltd', 'SME') RETURNING id")
                .param("owner", owner).query(UUID.class).single();
        try {
            assertThat(generatePosts(employer)).isEqualTo(POSTS);
            jdbc.sql("ANALYZE job").update();

            List<SearchService.Criteria> searches = List.of(
                    criteria(null, null, null, null, null, null, null, SearchSort.NEWEST),
                    criteria("driver", null, null, null, null, null, null, SearchSort.NEWEST),
                    criteria("ড্রাইভার", null, null, null, 15_000, null, WorkShift.NIGHT, SearchSort.WAGE),
                    criteria("draiver pickup", 23.8069, 90.3687, 15, null, JobType.FULL_TIME, null, SearchSort.NEAREST),
                    criteria(null, 23.8069, 90.3687, 10, 500, null, null, SearchSort.NEAREST));
            for (SearchService.Criteria criteria : searches) run(criteria);   // warm up: plans, caches, JIT

            List<Long> millis = new ArrayList<>();
            for (int i = 0; i < RUNS; i++) {
                for (SearchService.Criteria criteria : searches) {
                    long start = System.nanoTime();
                    SearchService.Result result = run(criteria);
                    millis.add((System.nanoTime() - start) / 1_000_000);
                    assertThat(result.items()).isNotEmpty();
                }
            }
            millis.sort(null);
            long p95 = millis.get((int) Math.ceil(millis.size() * 0.95) - 1);
            long max = millis.getLast();

            List<String> plan = explain("draiver pickup", 23.8069, 90.3687, 15);
            String report = "Job search with %d live posts: %d searches, p95 %d ms, slowest %d ms (target %d ms)%n%n"
                    .formatted(POSTS, millis.size(), p95, max, TARGET_MILLIS)
                    + "EXPLAIN (ANALYZE, BUFFERS) of q=draiver pickup, 15 km from Mirpur 10, nearest first:%n%n"
                    .formatted() + String.join(System.lineSeparator(), plan) + System.lineSeparator();
            Files.createDirectories(EXPLAIN.getParent());
            Files.writeString(EXPLAIN, report, StandardCharsets.UTF_8);
            System.out.println(report);
            assertThat(p95).as("95th percentile in ms").isLessThan(TARGET_MILLIS);
        } finally {
            jdbc.sql("DELETE FROM job WHERE employer_id = :employer").param("employer", employer).update();
            jdbc.sql("DELETE FROM employer WHERE id = :employer").param("employer", employer).update();
            jdbc.sql("DELETE FROM app_user WHERE id = :owner").param("owner", owner).update();
        }
    }

    private SearchService.Result run(SearchService.Criteria criteria) {
        return search.search(criteria, null, "timing:" + UUID.randomUUID());   // never rate limited
    }

    private static SearchService.Criteria criteria(String q, Double lat, Double lng, Integer radiusKm, Integer wageMin,
                                                   JobType type, WorkShift shift, SearchSort sort) {
        return new SearchService.Criteria(q, null, lat, lng, radiusKm, wageMin,
                wageMin != null && wageMin < 2_000 ? WagePeriod.DAILY : null, type, shift, sort, null, null, false);
    }

    /** The heaviest search's SQL, exactly as JobSearch sends it, run with EXPLAIN ANALYZE. */
    private List<String> explain(String q, double lat, double lng, int radiusKm) {
        SearchFilters filters = new SearchFilters(Keywords.parse(q, taxonomy), null, Origin.map(lat, lng), radiusKm,
                null, JobType.FULL_TIME, null);
        SearchQuery.Sql sql = SearchQuery.page(filters, SearchSort.NEAREST, null,
                Instant.now().truncatedTo(ChronoUnit.MICROS), 0.5, SearchService.PAGE_SIZE + 1);
        Map<String, Object> params = sql.params();
        return jdbc.sql("EXPLAIN (ANALYZE, BUFFERS) " + sql.text()).params(params).query(String.class).list();
    }

    /**
     * 1,000 live posts: ten kinds of work in Bangla and English, around Dhaka and Gazipur (latitude 23.70–23.99,
     * longitude 90.30–90.54), every job type and shift, day and month wages, published over the last 17 hours.
     */
    private int generatePosts(UUID employer) {
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         job_type, shift, hours, wage_min, wage_max, wage_period, wage_monthly_max,
                                         latitude, longitude, area_name, remote, status, published_at, expires_at)
                        SELECT :employer,
                               (ARRAY['ড্রাইভার', 'পিকআপ ড্রাইভার', 'সিকিউরিটি গার্ড', 'সেলাই মেশিন অপারেটর', 'ইলেকট্রিশিয়ান',
                                      'রাজমিস্ত্রি', 'বাবুর্চি', 'ডেলিভারি রাইডার', 'গুদাম সহকারী', 'ক্যাশিয়ার'])[1 + i % 10],
                               (ARRAY['Driver', 'Pickup driver', 'Security guard', 'Sewing machine operator', 'Electrician',
                                      'Mason', 'Cook', 'Delivery rider', 'Warehouse helper', 'Cashier'])[1 + i % 10],
                               'কাজের বিবরণ', 'About the work',
                               (ARRAY['driver', 'pickup-driver', 'security-guard', 'sewing-operator', 'electrician',
                                      'mason', 'cook', 'delivery-rider', 'warehouse-helper', 'cashier'])[1 + i % 10],
                               (ARRAY['FULL_TIME', 'PART_TIME', 'TEMPORARY'])[1 + i % 3],
                               (ARRAY['DAY', 'NIGHT', 'FLEXIBLE'])[1 + (i / 3) % 3],
                               '08:00-17:00',
                               CASE WHEN i % 4 = 0 THEN 500 + (i % 15) * 50 ELSE 8000 + (i % 20) * 500 END,
                               CASE WHEN i % 4 = 0 THEN 700 + (i % 15) * 50 ELSE 10000 + (i % 20) * 700 END,
                               CASE WHEN i % 4 = 0 THEN 'DAILY' ELSE 'MONTHLY' END,
                               CASE WHEN i % 4 = 0 THEN (700 + (i % 15) * 50) * 26 ELSE 10000 + (i % 20) * 700 END,
                               23.70 + (i % 37) * 0.008, 90.30 + (i % 41) * 0.006, 'Dhaka', false, 'PUBLISHED',
                               now() - make_interval(mins => i), now() - make_interval(mins => i) + interval '30 days'
                        FROM generate_series(1, :posts) AS i""")
                .param("employer", employer).param("posts", POSTS).update();
    }
}
