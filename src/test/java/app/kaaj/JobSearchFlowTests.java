package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import app.kaaj.seeker.WagePeriod;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M2-1 end to end: job search and saved jobs through the real HTTP API (sessions, CSRF, roles), on a real
 * PostgreSQL with PostGIS and pg_trgm started from docker/db/Dockerfile (see {@link TestDatabase}). Before the tests,
 * 41 live posts in Bangla and English around Dhaka and Gazipur, and a closed, an expired, a paused and a draft one, are
 * written straight into the database ({@link #loadPosts}). Each test looks at those posts in its results, so the posts
 * other tests add never disturb it. Guests search from a new network address each time, because the rate limit
 * (60 searches a minute, as in application.yml) counts per address. Needs Docker Desktop running.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "kaaj.search.max-saved=3",
        "spring.docker.compose.enabled=false"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JobSearchFlowTests {
    static final String SEARCH = "/api/v1/jobs";
    static final String SAVED = "/api/v1/seeker/saved-jobs";
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    /** Mirpur 10, Dhaka: the point most tests measure from, and the job seekers' home area. */
    static final double LAT = 23.8069;
    static final double LNG = 90.3687;
    static final List<String> DRIVERS = List.of("d1", "d2", "d3", "d4", "d5", "d6", "far");

    /** Where the posts are. Distances from Mirpur 10 are about: Mirpur 1 2 km, Gulshan 4.3, Dhanmondi 6.8, Uttara 7.8,
     * Naya Paltan 9, Motijheel 9.6, Tongi 10, Savar 11.9, Chowrasta 22.1, Narayanganj 24.4, Chattogram 215. */
    enum Place {
        MIRPUR_10(23.8069, 90.3687, "Mirpur 10, Dhaka"),
        MIRPUR_1(23.7957, 90.3537, "Mirpur 1, Dhaka"),
        GULSHAN(23.7925, 90.4078, "Gulshan 1, Dhaka"),
        DHANMONDI(23.7461, 90.3742, "Dhanmondi, Dhaka"),
        UTTARA(23.8759, 90.3795, "Uttara, Dhaka"),
        NAYA_PALTAN(23.7370, 90.4129, "নয়াপল্টন, ঢাকা"),   // য় as one character, as some keyboards type it
        MOTIJHEEL(23.7330, 90.4172, "Motijheel, Dhaka"),
        TONGI(23.8916, 90.4023, "Tongi, Gazipur"),
        SAVAR(23.8583, 90.2667, "Savar, Dhaka"),
        CHOWRASTA(23.9999, 90.4203, "Chowrasta, Gazipur"),
        NARAYANGANJ(23.6238, 90.5000, "Narayanganj"),
        CHATTOGRAM(22.3569, 91.7832, "Agrabad, Chattogram"),
        REMOTE(null, null, null);

        final Double latitude;
        final Double longitude;
        final String area;

        Place(Double latitude, Double longitude, String area) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.area = area;
        }
    }

    /** A post of the fixture, published {@code hoursAgo} hours ago by a verified employer, or by one who isn't. */
    record Post(String key, String titleBn, String titleEn, String occupation, String type, String shift, int wageMin,
                int wageMax, String period, Place place, int hoursAgo, boolean verified) {}

    static final List<Post> LIVE = List.of(
            new Post("d1", "ড্রাইভার", "Driver", "driver", "FULL_TIME", "DAY", 18000, 22000, "MONTHLY", Place.MIRPUR_10, 1, true),
            new Post("r1", "ডেলিভারি রাইডার", "Delivery rider", "delivery-rider", "PART_TIME", "FLEXIBLE", 500, 700, "DAILY", Place.DHANMONDI, 2, true),
            new Post("d2", "পিকআপ ড্রাইভার", "Pickup driver", "pickup-driver", "FULL_TIME", "DAY", 15000, 20000, "MONTHLY", Place.TONGI, 3, true),
            new Post("r2", "ফুড ডেলিভারি রাইডার", "Food delivery rider", "delivery-rider", "PART_TIME", "NIGHT", 12000, 15000, "MONTHLY", Place.UTTARA, 4, false),
            new Post("d3", "প্রাইভেট কার ড্রাইভার", "Private car driver", "car-driver", "FULL_TIME", "FLEXIBLE", 20000, 25000, "MONTHLY", Place.GULSHAN, 5, false),
            new Post("s1", "সিকিউরিটি গার্ড", "Security guard", "security-guard", "FULL_TIME", "NIGHT", 12000, 14000, "MONTHLY", Place.UTTARA, 6, true),
            new Post("d4", "বাস ড্রাইভার", "Bus driver", "bus-driver", "FULL_TIME", "NIGHT", 900, 1100, "DAILY", Place.CHOWRASTA, 7, true),
            new Post("s2", "নিরাপত্তা প্রহরী", "Factory security guard", "security-guard", "FULL_TIME", "DAY", 13000, 15000, "MONTHLY", Place.TONGI, 8, true),
            // the title doesn't say "driver" in any language: found through its category
            new Post("d5", "গাড়ি চালক", "গাড়ি চালক", "driver", "TEMPORARY", "DAY", 800, 1000, "DAILY", Place.SAVAR, 9, false),
            new Post("s3", "দারোয়ান", "Gatekeeper", "security-guard", "FULL_TIME", "FLEXIBLE", 10000, 12000, "MONTHLY", Place.MIRPUR_1, 10, false),
            new Post("d6", "ট্রাক ড্রাইভার (রাতের শিফট)", "Truck driver (night shift)", "pickup-driver", "FULL_TIME", "NIGHT", 22000, 28000, "MONTHLY", Place.NARAYANGANJ, 11, true),
            new Post("g1", "সেলাই মেশিন অপারেটর", "Sewing machine operator", "sewing-operator", "FULL_TIME", "DAY", 12500, 16000, "MONTHLY", Place.CHOWRASTA, 12, true),
            new Post("g2", "গার্মেন্টস হেলপার", "Garment helper", "garment-helper", "FULL_TIME", "DAY", 9000, 11000, "MONTHLY", Place.SAVAR, 12, true),
            new Post("g3", "কোয়ালিটি ইন্সপেক্টর", "Quality inspector", "quality-inspector", "FULL_TIME", "DAY", 16000, 20000, "MONTHLY", Place.TONGI, 16, true),
            new Post("g4", "ওভারলক অপারেটর", "Overlock operator", "sewing-operator", "FULL_TIME", "NIGHT", 13000, 17000, "MONTHLY", Place.NARAYANGANJ, 18, false),
            new Post("e1", "ইলেকট্রিশিয়ান", "Electrician", "electrician", "TEMPORARY", "DAY", 1000, 1200, "DAILY", Place.MOTIJHEEL, 20, true),
            new Post("p1", "প্লাম্বার", "Plumber", "plumber", "TEMPORARY", "DAY", 900, 1100, "DAILY", Place.DHANMONDI, 22, false),
            new Post("m1", "রাজমিস্ত্রি", "Mason", "mason", "TEMPORARY", "DAY", 800, 1000, "DAILY", Place.SAVAR, 24, true),
            new Post("c1", "কাঠমিস্ত্রি", "Carpenter", "carpenter", "TEMPORARY", "DAY", 850, 1050, "DAILY", Place.UTTARA, 26, true),
            new Post("w1", "ওয়েল্ডার", "Welder", "welder", "FULL_TIME", "DAY", 18000, 24000, "MONTHLY", Place.TONGI, 28, true),
            new Post("mm", "মোটর মেকানিক", "Motor mechanic", "motor-mechanic", "FULL_TIME", "DAY", 15000, 19000, "MONTHLY", Place.MIRPUR_10, 30, false),
            new Post("ac", "এসি টেকনিশিয়ান", "AC technician", "ac-technician", "FULL_TIME", "FLEXIBLE", 17000, 22000, "MONTHLY", Place.GULSHAN, 32, true),
            new Post("ck", "বাবুর্চি", "Cook", "cook", "FULL_TIME", "DAY", 14000, 18000, "MONTHLY", Place.MOTIJHEEL, 34, true),
            new Post("kh", "কিচেন হেলপার", "Kitchen helper", "kitchen-helper", "PART_TIME", "NIGHT", 8000, 10000, "MONTHLY", Place.GULSHAN, 36, true),
            new Post("wt", "ওয়েটার", "Waiter", "waiter", "PART_TIME", "FLEXIBLE", 400, 600, "DAILY", Place.DHANMONDI, 38, false),
            new Post("dw", "গৃহকর্মী", "Domestic worker", "domestic-worker", "FULL_TIME", "DAY", 8000, 10000, "MONTHLY", Place.GULSHAN, 40, true),
            new Post("cg", "রোগীর সেবাকর্মী", "Patient caregiver", "caregiver", "FULL_TIME", "NIGHT", 12000, 15000, "MONTHLY", Place.DHANMONDI, 42, true),
            new Post("cl", "পরিচ্ছন্নতাকর্মী", "Office cleaner", "cleaner", "PART_TIME", "DAY", 7000, 9000, "MONTHLY", Place.NAYA_PALTAN, 44, false),
            new Post("sp", "দোকানের বিক্রয়কর্মী", "Shop salesperson", "salesperson", "FULL_TIME", "DAY", 10000, 13000, "MONTHLY", Place.MIRPUR_1, 46, true),
            new Post("cs", "ক্যাশিয়ার", "Cashier", "cashier", "FULL_TIME", "DAY", 12000, 15000, "MONTHLY", Place.UTTARA, 48, true),
            new Post("oa", "অফিস সহকারী", "Office assistant", "office-assistant", "FULL_TIME", "DAY", 11000, 13000, "MONTHLY", Place.MOTIJHEEL, 50, false),
            new Post("rc", "রিসেপশনিস্ট", "Receptionist", "receptionist", "FULL_TIME", "DAY", 13000, 16000, "MONTHLY", Place.GULSHAN, 52, true),
            new Post("wh", "গুদাম সহকারী", "Warehouse helper", "warehouse-helper", "FULL_TIME", "NIGHT", 10000, 12000, "MONTHLY", Place.NARAYANGANJ, 54, true),
            new Post("ld", "লোডার", "Loader", "loader", "TEMPORARY", "FLEXIBLE", 600, 800, "DAILY", Place.TONGI, 56, true),
            new Post("fw", "কারখানা শ্রমিক", "Factory worker", "factory-worker", "FULL_TIME", "DAY", 10000, 12500, "MONTHLY", Place.CHOWRASTA, 58, true),
            new Post("mo", "মেশিন অপারেটর", "Machine operator", "machine-operator", "FULL_TIME", "NIGHT", 14000, 17000, "MONTHLY", Place.CHOWRASTA, 60, false),
            new Post("gd", "মালি", "Gardener", "gardener", "PART_TIME", "DAY", 6000, 8000, "MONTHLY", Place.DHANMONDI, 62, true),
            new Post("tl", "দর্জি", "Tailor", "tailor", "FULL_TIME", "DAY", 12000, 16000, "MONTHLY", Place.MIRPUR_10, 64, true),
            new Post("o1", "অনলাইন কাস্টমার সাপোর্ট", "Online customer support", "office-assistant", "PART_TIME", "FLEXIBLE", 10000, 14000, "MONTHLY", Place.REMOTE, 66, true),
            new Post("o2", "অনলাইন ডাটা এন্ট্রি", "Online data entry", "office-assistant", "PART_TIME", "FLEXIBLE", 10000, 14000, "MONTHLY", Place.REMOTE, 66, true),
            new Post("far", "ড্রাইভার (চট্টগ্রাম)", "Driver in Chattogram", "driver", "FULL_TIME", "DAY", 17000, 21000, "MONTHLY", Place.CHATTOGRAM, 68, true));

    /** Driver posts nobody may find: closed, expired (the hourly job hasn't closed it yet), paused, and a draft. */
    static final List<String> NOT_LIVE = List.of("x1", "x2", "x3", "x4");

    record Account(UUID id, String email, MockHttpSession session) {}

    /** One page of results; {@code keys} are the fixture's posts among them, in their order. */
    record Page(List<String> keys, List<String> ids, List<Map<String, Object>> items, String nextCursor, Integer total,
                DocumentContext json) {}

    static final Configuration LENIENT = Configuration.defaultConfiguration().addOptions(Option.DEFAULT_PATH_LEAF_TO_NULL);

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    final Map<String, UUID> posts = new LinkedHashMap<>();
    final Map<String, String> keyById = new HashMap<>();
    final AtomicInteger addresses = new AtomicInteger();
    UUID karimTransport;

    @Test
    void conversationalFiltersUseTheExistingSearchAndRespectGuaranteedPay() throws Exception {
        mvc.perform(post(SEARCH + "/interpret").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"text":"Mirpur e diner shift e driver er kaj chai. Mashe kom pokkhe 20 hajar taka.","useAi":true}
                        """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.occupation").value("driver"))
                .andExpect(jsonPath("$.area").value("Mirpur")).andExpect(jsonPath("$.shift").value("DAY"))
                .andExpect(jsonPath("$.wageMin").value(20000)).andExpect(jsonPath("$.wagePeriod").value("MONTHLY"))
                .andExpect(jsonPath("$.guaranteed").value(true)).andExpect(jsonPath("$.aiUsed").value(false));
        mvc.perform(post(SEARCH + "/interpret").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"৫ কিলোমিটারের মধ্যে দেখাও।\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.radiusKm").value(5))
                .andExpect(jsonPath("$.occupation").value(nullValue())).andExpect(jsonPath("$.wageMin").value(nullValue()));
        assertThat(search("occupation", "driver", "area", "মিরপুর ১০", "wageMin", 20000).keys()).containsExactly("d1");
        assertThat(search("occupation", "driver", "area", "Mirpur", "wageMin", 20000, "guaranteed", true).keys()).isEmpty();
        assertThat(search("occupation", "driver", "area", "Mirpur", "wageMin", 18000, "guaranteed", true).keys()).containsExactly("d1");
        assertThat(search("occupation", "driver", "area", "Mirpur 1").keys()).isEmpty();
        assertThat(search("occupation", "driver", "area", "%").keys()).isEmpty();
    }

    @Test
    void banglaSearchAndShortRepliesUseRealTaxonomyWithoutInventingNewOccupations() throws Exception {
        mvc.perform(post(SEARCH + "/interpret").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"text":"মিরপুরে দিনের শিফটে ড্রাইভারের কাজ চাই। মাসে কমপক্ষে ২০ হাজার টাকা।"}
                        """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.occupation").value("driver"))
                .andExpect(jsonPath("$.area").value("মিরপুর")).andExpect(jsonPath("$.shift").value("DAY"))
                .andExpect(jsonPath("$.wageMin").value(20000)).andExpect(jsonPath("$.wagePeriod").value("MONTHLY"))
                .andExpect(jsonPath("$.guaranteed").value(true));
        for (String edit : List.of("রাতের শিফট", "বেতন বাদ দিন", "মাসে ২৫ হাজার", "any shift",
                "temporary jobs", "full time", "within 3 km instead", "clear all", "only night shift")) {
            mvc.perform(post(SEARCH + "/interpret").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"text\":\"" + edit + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.occupation").value(nullValue()));
        }
        mvc.perform(post(SEARCH + "/interpret").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"driver\"}"))
                .andExpect(status().isForbidden());
        assertThat(search("occupation", "driver", "area", "Savar", "wageMin", 20800, "guaranteed", true).keys()).containsExactly("d5");
        assertThat(search("occupation", "driver", "area", "Savar", "wageMin", 20801, "guaranteed", true).keys()).isEmpty();
    }

    @BeforeAll
    void loadPosts() {
        UUID admin = createUser("ADMIN").id();
        karimTransport = employer("Karim Transport", admin);
        UUID rahimStore = employer("Rahim Store", null);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        for (Post post : LIVE) {
            Instant published = now.minus(Duration.ofHours(post.hoursAgo()));
            remember(post.key(), insert(post, post.verified() ? karimTransport : rahimStore, "PUBLISHED", published,
                    published.plus(Duration.ofDays(30)), null));
        }
        Post driver = LIVE.getFirst();
        remember("x1", insert(titled(driver, "ড্রাইভার (বন্ধ)", "Driver (closed)"), karimTransport, "CLOSED",
                now.minus(Duration.ofDays(5)), now.plus(Duration.ofDays(25)), now.minus(Duration.ofDays(1))));
        remember("x2", insert(titled(driver, "ড্রাইভার (মেয়াদ শেষ)", "Driver (expired)"), karimTransport, "PUBLISHED",
                now.minus(Duration.ofDays(40)), now.minus(Duration.ofDays(10)), null));
        remember("x3", insert(titled(driver, "ড্রাইভার (বিরতি)", "Driver (paused)"), karimTransport, "PAUSED",
                now.minus(Duration.ofDays(2)), now.plus(Duration.ofDays(28)), null));
        remember("x4", jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, occupation_code)
                        VALUES (:employer, 'ড্রাইভার খসড়া', 'Driver draft', 'driver') RETURNING id""")
                .param("employer", karimTransport).query(UUID.class).single());
    }

    // ------------------------------------------------------------------ keywords

    @Test
    void driverDraiverAndBanglaFindTheSameDriverPosts() throws Exception {
        for (String q : List.of("driver", "draiver", "ড্রাইভার", "Drivers", "ড্রাইভারের", "DRIVER job lagbe")) {
            Page page = search("q", q);
            assertThat(page.keys()).as(q).containsExactlyElementsOf(DRIVERS);   // newest first
            assertThat(page.total()).as(q).isEqualTo(7);
        }
    }

    @Test
    void nearSpellingsFindTheirTradeAndNoOther() throws Exception {
        assertThat(search("q", "plambar").keys()).containsExactly("p1");
        assertThat(search("q", "electrishan").keys()).containsExactly("e1");
        assertThat(search("q", "securiti").keys()).containsExactly("s1", "s2", "s3");
        assertThat(search("q", "rider").keys()).containsExactly("r1", "r2");               // no drivers
        // a short word only as it is written: carpenters and caregivers have "car" in them, the cashier doesn't
        assertThat(search("q", "car").keys()).containsExactly("d3", "c1", "cg");
        assertThat(search("q", "astronaut").keys()).isEmpty();
    }

    @Test
    void everyWordMustMatchAndPlaceNamesCount() throws Exception {
        assertThat(search("q", "mirpur").keys()).containsExactly("d1", "s3", "mm", "sp", "tl");
        assertThat(search("q", "driver mirpur").keys()).containsExactly("d1");
        assertThat(search("q", "ড্রাইভার চাকরি লাগবে tongi").keys()).containsExactly("d2");
        // য় typed as one character or as য and a nukta is the same letter, in the search and in the post
        assertThat(search("q", "নয়াপল্টন").keys()).containsExactly("cl");
        assertThat(search("q", "নয়াপল্টন").keys()).containsExactly("cl");
    }

    // ------------------------------------------------------------------ filters

    @Test
    void eachFilterAlone() throws Exception {
        assertThat(search("occupation", "security-guard").keys()).containsExactly("s1", "s2", "s3");
        assertThat(search("type", "TEMPORARY").keys()).containsExactly("d5", "e1", "p1", "m1", "c1", "ld");

        // a night shift also takes the posts where the worker chooses the shift
        Page night = search("shift", "NIGHT");
        assertThat(night.keys()).containsExactlyInAnyOrder("d4", "d6", "r2", "s1", "g4", "kh", "cg", "wh", "mo",
                "d3", "r1", "s3", "ac", "wt", "ld", "o1", "o2");
        assertThat(night.items()).extracting(item -> item.get("shift")).containsOnly("NIGHT", "FLEXIBLE");
        assertThat(search("shift", "FLEXIBLE").keys())
                .containsExactlyInAnyOrder("d3", "r1", "s3", "ac", "wt", "ld", "o1", "o2");

        // the lowest pay, as a day's wage or a month's: 1,000 taka a day is 26,000 a month
        List<String> wellPaid = List.of("d4", "d5", "d6", "e1", "p1", "m1", "c1");
        assertThat(search("wageMin", 1000, "wagePeriod", "DAILY").keys()).containsExactlyInAnyOrderElementsOf(wellPaid);
        assertThat(search("wageMin", 26000).keys()).containsExactlyInAnyOrderElementsOf(wellPaid);
        assertThat(search("wageMin", 26001, "wagePeriod", "MONTHLY").keys()).containsExactlyInAnyOrder("d4", "d6", "e1", "p1", "c1");

        // a distance from a point on the map; remote posts always pass, without a distance
        Page near = search("lat", LAT, "lng", LNG, "radiusKm", 5);
        assertThat(near.keys()).containsExactlyInAnyOrder("d1", "mm", "tl", "s3", "sp", "d3", "ac", "kh", "dw", "rc", "o1", "o2");
        assertThat(near.items()).filteredOn(item -> Boolean.TRUE.equals(item.get("remote")))
                .extracting(item -> item.get("distanceKm")).containsExactly(null, null);
        // 15 km: all of Dhaka, Tongi and Savar (33 posts, two pages); not Gazipur Chowrasta, Narayanganj or Chattogram
        assertThat(allKeys("lat", LAT, "lng", LNG, "radiusKm", 15)).containsExactlyInAnyOrder(
                "d1", "mm", "tl", "s3", "sp", "d3", "ac", "kh", "dw", "rc", "r1", "p1", "wt", "cg", "gd", "r2", "s1",
                "c1", "cs", "cl", "e1", "ck", "oa", "d2", "s2", "g3", "w1", "ld", "d5", "g2", "m1", "o1", "o2");
    }

    @Test
    void filtersCombine() throws Exception {
        assertThat(search("q", "driver", "shift", "NIGHT", "wageMin", 25000).keys()).containsExactly("d3", "d4", "d6");
        assertThat(search("q", "ড্রাইভার", "shift", "NIGHT", "wageMin", 25000, "type", "FULL_TIME",
                "lat", LAT, "lng", LNG, "radiusKm", 15).keys()).containsExactly("d3");
        assertThat(search("q", "driver", "occupation", "bus-driver").keys()).containsExactly("d4");
    }

    @Test
    void aCardHasWhatTheJobCardShows() throws Exception {
        Page page = search("q", "bus driver", "lat", LAT, "lng", LNG);
        assertThat(page.keys()).containsExactly("d4");
        Map<String, Object> card = page.items().getFirst();
        assertThat(card).containsEntry("titleBn", "বাস ড্রাইভার").containsEntry("titleEn", "Bus driver")
                .containsEntry("occupation", "bus-driver").containsEntry("wageMin", 900).containsEntry("wageMax", 1100)
                .containsEntry("wagePeriod", "DAILY").containsEntry("wageMonthlyMax", 28600)
                .containsEntry("areaName", "Chowrasta, Gazipur").containsEntry("remote", false)
                .containsEntry("jobType", "FULL_TIME").containsEntry("shift", "NIGHT").containsEntry("hours", "08:00-17:00")
                .containsKeys("publishedAt", "openings", "deadline")
                .doesNotContainKeys("contactPhone", "descriptionBn", "status");
        assertThat((Double) card.get("distanceKm")).isBetween(21.0, 23.5);
        assertThat(page.json().read("$.items[0].employer.name", String.class)).isEqualTo("Karim Transport");
        assertThat(page.json().read("$.items[0].employer.verified", Boolean.class)).isTrue();
        assertThat(search("q", "প্রাইভেট কার").json().read("$.items[0].employer.verified", Boolean.class)).isFalse();
    }

    // ------------------------------------------------------------------ sorting and pages

    @Test
    void sortsByNewestNearestAndHighestWage() throws Exception {
        assertThat(search("q", "driver", "sort", "NEWEST").keys()).containsExactlyElementsOf(DRIVERS);
        assertThat(search("q", "driver", "sort", "WAGE").keys()).containsExactly("d4", "d6", "d5", "d3", "d1", "far", "d2");

        Page nearest = search("q", "driver", "sort", "NEAREST", "lat", LAT, "lng", LNG);
        assertThat(nearest.keys()).containsExactly("d1", "d3", "d2", "d5", "d4", "d6", "far");
        assertThat(nearest.json().read("$.origin.source", String.class)).isEqualTo("MAP");
        List<Double> km = nearest.json().read("$.items[*].distanceKm");
        assertThat(km).isSorted();
        assertThat(km.getFirst()).isEqualTo(0.0);
        assertThat(km.get(1)).isBetween(4.0, 4.6);

        // remote posts come last when sorting by distance
        Page remoteLast = search("lat", LAT, "lng", LNG, "radiusKm", 5, "sort", "NEAREST");
        List<String> keys = remoteLast.keys();
        assertThat(keys.subList(keys.size() - 2, keys.size())).containsExactlyInAnyOrder("o1", "o2");
        assertThat(keys.subList(0, 3)).containsExactlyInAnyOrder("d1", "mm", "tl");   // all three at 0 km
    }

    @Test
    void pagesNeverRepeatOrSkipAPostInAnySort() throws Exception {
        List<String> live = LIVE.stream().map(post -> id(post.key()).toString()).toList();
        List<String> hidden = NOT_LIVE.stream().map(key -> id(key).toString()).toList();
        for (Object[] params : List.of(new Object[] {"sort", "NEWEST"}, new Object[] {"sort", "WAGE"},
                new Object[] {"sort", "NEAREST", "lat", LAT, "lng", LNG})) {
            String sort = (String) params[1];
            Page page = search(params);
            Integer total = page.total();
            List<Map<String, Object>> all = new ArrayList<>(page.items());
            while (page.nextCursor() != null) {
                assertThat(page.items()).as(sort).hasSize(20);
                page = search(with(params, "cursor", page.nextCursor()));
                assertThat(page.total()).as("only the first page counts").isNull();
                all.addAll(page.items());
            }
            List<String> ids = all.stream().map(item -> (String) item.get("id")).toList();
            assertThat(ids).as(sort).doesNotHaveDuplicates().hasSize(total).containsAll(live)
                    .doesNotContainAnyElementsOf(hidden);
            assertThat(all).as(sort).isSortedAccordingTo(order(sort));
        }
    }

    @Test
    void closedExpiredPausedAndDraftPostsNeverAppear() throws Exception {
        Page drivers = search("q", "driver");   // their titles all say "Driver"
        assertThat(drivers.keys()).doesNotContainAnyElementsOf(NOT_LIVE);
        assertThat(search("q", "closed").keys()).isEmpty();
        assertThat(search("q", "expired").keys()).isEmpty();
        assertThat(search("q", "paused").keys()).isEmpty();
        assertThat(search("q", "draft").keys()).isEmpty();
    }

    // ------------------------------------------------------------------ the job seeker's home area

    @Test
    void aJobSeekerMeasuresFromTheirHomeAreaUnlessTheyPickAPoint() throws Exception {
        Account seeker = seekerAtHome();
        Page nearest = search(seeker, "q", "driver", "sort", "NEAREST");
        assertThat(nearest.keys()).containsExactly("d1", "d3", "d2", "d5", "d4", "d6", "far");
        assertThat(nearest.json().read("$.origin.source", String.class)).isEqualTo("HOME");
        assertThat(nearest.json().read("$.origin.area", String.class)).isEqualTo("Mirpur 10, Dhaka");
        assertThat(search(seeker, "q", "driver", "radiusKm", 5).keys()).containsExactly("d1", "d3");
        // a point on the map wins: from Uttara the pickup driver in Tongi is the nearest
        assertThat(search(seeker, "q", "driver", "sort", "NEAREST", "lat", 23.8759, "lng", 90.3795).keys().getFirst())
                .isEqualTo("d2");
        // without a point, results have no distance and no origin for guests
        assertThat(search("q", "driver").json().read("$.origin", Object.class)).isNull();

        Account withoutProfile = account("SEEKER");
        error(mvc.perform(get(SEARCH).param("sort", "NEAREST").session(withoutProfile.session())), 400,
                "search.location.needed");
        Account employer = account("EMPLOYER");
        assertThat(search(employer, "q", "driver").keys()).containsExactlyElementsOf(DRIVERS);   // anyone can search
    }

    // ------------------------------------------------------------------ the request

    @Test
    void refusesWhatItCannotSearch() throws Exception {
        refused("search.location.incomplete", "lat", 23.8);
        refused("search.location.needed", "radiusKm", 5);
        refused("search.location.needed", "sort", "NEAREST");
        refused("search.occupation.unknown", "occupation", "astronaut")
                .andExpect(jsonPath("$.detail").value(containsString("astronaut")));
        refused("error.bad-cursor", "cursor", "not-a-cursor");
        String newest = search().nextCursor();
        assertThat(newest).isNotNull();
        refused("error.bad-cursor", "sort", "WAGE", "cursor", newest);   // a cursor only works with its own sort
    }

    @Test
    void checksEachParameter() throws Exception {
        invalid("lat", "lat", 95, "lng", 90);
        invalid("lng", "lat", 23.8, "lng", -181);
        invalid("radiusKm", "lat", 23.8, "lng", 90.4, "radiusKm", 0);
        invalid("radiusKm", "lat", 23.8, "lng", 90.4, "radiusKm", 101);
        invalid("wageMin", "wageMin", 0);
        invalid("occupation", "occupation", "x".repeat(61));
        // not a value at all
        invalid("sort", "sort", "FARTHEST");
        invalid("type", "type", "CONTRACT");
        invalid("lat", "lat", "north", "lng", 90);
    }

    @Test
    void sixtySearchesAMinuteFromOneAddress() throws Exception {
        // the count starts again each minute: if a new minute begins during the loop, 429 comes later, at most 120 in
        int allowed = 0;
        MvcResult result;
        while (true) {
            result = mvc.perform(get(SEARCH).with(from("203.0.113.60"))).andReturn();
            if (result.getResponse().getStatus() == 429) break;
            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(++allowed).as("searches allowed before 429").isLessThanOrEqualTo(120);
        }
        assertThat(allowed).isBetween(60, 120);
        assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.code"))
                .isEqualTo("search.too-many");
        mvc.perform(get(SEARCH).with(from("203.0.113.61"))).andExpect(status().isOk());   // someone else still can
    }

    // ------------------------------------------------------------------ saved jobs

    @Test
    void aJobSeekerSavesJobsAndFindsThemAgain() throws Exception {
        Account seeker = account("SEEKER");
        save(seeker, id("d1")).andExpect(status().isNoContent());
        save(seeker, id("s1")).andExpect(status().isNoContent());
        save(seeker, id("d1")).andExpect(status().isNoContent());   // again: nothing changes
        assertThat(savedIds(seeker)).containsExactly(id("s1"), id("d1"));
        assertThat(jdbc.sql("SELECT count(*) FROM saved_job WHERE user_id = :user").param("user", seeker.id())
                .query(Long.class).single()).isEqualTo(2);

        mvc.perform(get(SAVED).session(seeker.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].job.id").value(id("s1").toString()))
                .andExpect(jsonPath("$.items[0].job.titleEn").value("Security guard"))
                .andExpect(jsonPath("$.items[0].job.employer.verified").value(true))
                .andExpect(jsonPath("$.items[0].state").value("OPEN"))
                .andExpect(jsonPath("$.items[1].job.id").value(id("d1").toString()))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));

        // only live posts
        error(save(seeker, id("x1")), 404, "job.not-found");
        error(save(seeker, id("x3")), 404, "job.not-found");
        error(save(seeker, UUID.randomUUID()), 404, "job.not-found");

        // at most kaaj.search.max-saved (3 in these tests)
        save(seeker, id("d2")).andExpect(status().isNoContent());
        error(save(seeker, id("d3")), 409, "search.saved.too-many").andExpect(jsonPath("$.detail").value(containsString("3")));

        // removing twice is fine, and makes room
        remove(seeker, id("d1")).andExpect(status().isNoContent());
        remove(seeker, id("d1")).andExpect(status().isNoContent());
        save(seeker, id("d3")).andExpect(status().isNoContent());
        assertThat(savedIds(seeker)).containsExactly(id("d3"), id("d2"), id("s1"));

        // every job seeker sees only their own
        assertThat(savedIds(account("SEEKER"))).isEmpty();
    }

    @Test
    void aSavedJobThatClosesStaysInTheListMarked() throws Exception {
        Account seeker = account("SEEKER");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Post template = new Post("z", "বাগানের মালি", "Zinnia garden keeper", "gardener", "PART_TIME", "DAY", 5000, 6000,
                "MONTHLY", Place.CHATTOGRAM, 0, true);
        UUID paused = insert(template, karimTransport, "PUBLISHED", now, now.plus(Duration.ofDays(30)), null);
        UUID expired = insert(template, karimTransport, "PUBLISHED", now, now.plus(Duration.ofDays(30)), null);
        save(seeker, paused).andExpect(status().isNoContent());
        save(seeker, expired).andExpect(status().isNoContent());
        assertThat(savedStates(seeker)).containsExactly("OPEN", "OPEN");

        jdbc.sql("UPDATE job SET status = 'PAUSED' WHERE id = :id").param("id", paused).update();
        jdbc.sql("""
                        UPDATE job SET published_at = now() - interval '40 days', expires_at = now() - interval '1 hour'
                        WHERE id = :id""").param("id", expired).update();
        assertThat(savedStates(seeker)).containsExactly("CLOSED", "PAUSED");   // the last saved first
        assertThat(savedViewable(seeker)).containsExactly(true, true);         // both still open the public page

        jdbc.sql("UPDATE job SET status = 'CLOSED', closed_at = now() WHERE id = :id").param("id", paused).update();
        assertThat(savedStates(seeker)).containsExactly("CLOSED", "CLOSED");
        assertThat(savedViewable(seeker)).containsExactly(true, true);

        // Held for review or blocked: not shown publicly, so the card doesn't link
        jdbc.sql("UPDATE job SET status = 'IN_REVIEW', closed_at = NULL WHERE id = :id").param("id", paused).update();
        assertThat(savedViewable(seeker)).containsExactly(true, false);
        jdbc.sql("UPDATE job SET status = 'BLOCKED' WHERE id = :id").param("id", paused).update();
        assertThat(savedStates(seeker)).containsExactly("CLOSED", "CLOSED");
        assertThat(savedViewable(seeker)).containsExactly(true, false);
        assertThat(search("q", "zinnia").keys()).isEmpty();
        assertThat(search("q", "zinnia").total()).isZero();
        remove(seeker, paused).andExpect(status().isNoContent());   // a closed post can still be removed
        assertThat(savedIds(seeker)).containsExactly(expired);
    }

    @Test
    void savedJobsComeTwentyAPage() throws Exception {
        Account seeker = account("SEEKER");
        List<UUID> saved = LIVE.stream().limit(25).map(post -> id(post.key())).toList();
        for (int i = 0; i < saved.size(); i++) {   // straight into the database: the API allows only 3 here
            jdbc.sql("INSERT INTO saved_job (user_id, job_id, saved_at) VALUES (:user, :job, now() - make_interval(mins => :i))")
                    .param("user", seeker.id()).param("job", saved.get(i)).param("i", i).update();
        }
        DocumentContext first = json(mvc.perform(get(SAVED).session(seeker.session())).andExpect(status().isOk()));
        List<String> firstIds = first.read("$.items[*].job.id");
        String cursor = first.read("$.nextCursor");
        DocumentContext second = json(mvc.perform(get(SAVED).param("cursor", cursor).session(seeker.session()))
                .andExpect(status().isOk()));
        List<String> secondIds = second.read("$.items[*].job.id");
        assertThat(second.read("$.nextCursor", String.class)).isNull();
        List<String> all = new ArrayList<>(firstIds);
        all.addAll(secondIds);
        assertThat(firstIds).hasSize(20);
        assertThat(all).containsExactlyElementsOf(saved.stream().map(UUID::toString).toList());
        error(mvc.perform(get(SAVED).param("cursor", "nonsense").session(seeker.session())), 400, "error.bad-cursor");
    }

    @Test
    void savedJobsAreForJobSeekersOnly() throws Exception {
        mvc.perform(get(SAVED)).andExpect(status().isUnauthorized());
        mvc.perform(put(SAVED + "/" + id("d1")).with(csrf())).andExpect(status().isUnauthorized());
        Account employer = account("EMPLOYER");
        mvc.perform(get(SAVED).session(employer.session())).andExpect(status().isForbidden());
        mvc.perform(get(SAVED + "/ids").session(employer.session())).andExpect(status().isForbidden());
        save(employer, id("d1")).andExpect(status().isForbidden());
        // a job seeker's change needs the CSRF token
        Account seeker = account("SEEKER");
        mvc.perform(put(SAVED + "/" + id("d1")).session(seeker.session())).andExpect(status().isForbidden());
        mvc.perform(delete(SAVED + "/" + id("d1")).session(seeker.session())).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ helpers: the requests

    /** GET /api/v1/jobs as a guest, from a new network address each time. */
    private Page search(Object... params) throws Exception {
        return page(mvc.perform(query(params).with(from(nextAddress()))).andExpect(status().isOk()).andReturn());
    }

    private Page search(Account account, Object... params) throws Exception {
        return page(mvc.perform(query(params).session(account.session())).andExpect(status().isOk()).andReturn());
    }

    /** The fixture's posts on all the pages of a guest search. */
    private List<String> allKeys(Object... params) throws Exception {
        Page page = search(params);
        List<String> keys = new ArrayList<>(page.keys());
        while (page.nextCursor() != null) {
            page = search(with(params, "cursor", page.nextCursor()));
            keys.addAll(page.keys());
        }
        return keys;
    }

    private static MockHttpServletRequestBuilder query(Object... params) {
        MockHttpServletRequestBuilder request = get(SEARCH);
        for (int i = 0; i < params.length; i += 2) request.param(params[i].toString(), params[i + 1].toString());
        return request;
    }

    private static Object[] with(Object[] params, Object... more) {
        Object[] all = Arrays.copyOf(params, params.length + more.length);
        System.arraycopy(more, 0, all, params.length, more.length);
        return all;
    }

    private ResultActions refused(String code, Object... params) throws Exception {
        return error(mvc.perform(query(params).with(from(nextAddress()))), 400, code);
    }

    private void invalid(String field, Object... params) throws Exception {
        mvc.perform(query(params).with(from(nextAddress())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.validation"))
                .andExpect(jsonPath("$.errors." + field).exists());
    }

    private static ResultActions error(ResultActions result, int status, String code) throws Exception {
        return result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private String nextAddress() {
        int n = addresses.incrementAndGet();
        return "10.20." + n / 250 + "." + (n % 250 + 1);
    }

    private Page page(MvcResult result) throws Exception {
        DocumentContext json = JsonPath.using(LENIENT).parse(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        List<Map<String, Object>> items = json.read("$.items");
        List<String> ids = items.stream().map(item -> (String) item.get("id")).toList();
        List<String> keys = ids.stream().map(keyById::get).filter(Objects::nonNull).toList();
        return new Page(keys, ids, items, json.read("$.nextCursor"), json.read("$.total"), json);
    }

    private static DocumentContext json(ResultActions result) throws Exception {
        return JsonPath.using(LENIENT).parse(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** The order each sort promises: its value, then the id (PostgreSQL compares ids byte by byte, as their text). */
    private static Comparator<Map<String, Object>> order(String sort) {
        Comparator<Map<String, Object>> byId = Comparator.comparing(item -> (String) item.get("id"));
        return switch (sort) {
            case "NEWEST" -> Comparator.<Map<String, Object>, Instant>comparing(
                    item -> Instant.parse((String) item.get("publishedAt"))).thenComparing(byId).reversed();
            case "WAGE" -> Comparator.<Map<String, Object>, Integer>comparing(
                    item -> (Integer) item.get("wageMonthlyMax")).thenComparing(byId).reversed();
            // the card's distance is rounded to 100 m, so only the distance can be checked here
            default -> Comparator.comparing(item -> (Double) item.get("distanceKm"),
                    Comparator.nullsLast(Comparator.<Double>naturalOrder()));
        };
    }

    private ResultActions save(Account account, UUID jobId) throws Exception {
        return mvc.perform(put(SAVED + "/" + jobId).session(account.session()).with(csrf()));
    }

    private ResultActions remove(Account account, UUID jobId) throws Exception {
        return mvc.perform(delete(SAVED + "/" + jobId).session(account.session()).with(csrf()));
    }

    private List<UUID> savedIds(Account account) throws Exception {
        List<String> ids = json(mvc.perform(get(SAVED + "/ids").session(account.session())).andExpect(status().isOk()))
                .read("$.jobIds");
        return ids.stream().map(UUID::fromString).toList();
    }

    private List<String> savedStates(Account account) throws Exception {
        return json(mvc.perform(get(SAVED).session(account.session())).andExpect(status().isOk())).read("$.items[*].state");
    }

    private List<Boolean> savedViewable(Account account) throws Exception {
        return json(mvc.perform(get(SAVED).session(account.session())).andExpect(status().isOk()))
                .read("$.items[*].viewable");
    }

    // ------------------------------------------------------------------ helpers: the data

    private UUID id(String key) {
        return Objects.requireNonNull(posts.get(key), key);
    }

    private void remember(String key, UUID id) {
        posts.put(key, id);
        keyById.put(id.toString(), key);
    }

    private static Post titled(Post post, String titleBn, String titleEn) {
        return new Post(post.key(), titleBn, titleEn, post.occupation(), post.type(), post.shift(), post.wageMin(),
                post.wageMax(), post.period(), post.place(), post.hoursAgo(), post.verified());
    }

    /** A complete post (what a post that goes live needs), straight into the database. */
    private UUID insert(Post post, UUID employer, String status, Instant publishedAt, Instant expiresAt, Instant closedAt) {
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         job_type, shift, hours, wage_min, wage_max, wage_period, wage_monthly_max,
                                         latitude, longitude, area_name, remote, status, published_at, expires_at,
                                         closed_at)
                        VALUES (:employer, :titleBn, :titleEn, 'কাজের বিবরণ', 'About the work', :occupation, :type,
                                :shift, '08:00-17:00', :wageMin, :wageMax, :period, :monthly, :lat, :lng, :area,
                                :remote, :status, :publishedAt, :expiresAt, :closedAt)
                        RETURNING id""")
                .param("employer", employer)
                .param("titleBn", post.titleBn())
                .param("titleEn", post.titleEn())
                .param("occupation", post.occupation())
                .param("type", post.type())
                .param("shift", post.shift())
                .param("wageMin", post.wageMin())
                .param("wageMax", post.wageMax())
                .param("period", post.period())
                .param("monthly", WagePeriod.valueOf(post.period()).monthly(post.wageMax()))
                .param("lat", post.place().latitude, Types.DOUBLE)
                .param("lng", post.place().longitude, Types.DOUBLE)
                .param("area", post.place().area, Types.VARCHAR)
                .param("remote", post.place() == Place.REMOTE)
                .param("status", status)
                .param("publishedAt", publishedAt.atOffset(ZoneOffset.UTC))
                .param("expiresAt", expiresAt.atOffset(ZoneOffset.UTC))
                .param("closedAt", closedAt == null ? null : closedAt.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .query(UUID.class).single();
    }

    /** A business, verified by {@code admin} (the "Verified" badge), or not verified when admin is null. */
    private UUID employer(String name, UUID admin) {
        UUID owner = createUser("EMPLOYER").id();
        if (admin == null) {
            return jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, :name, 'SME') RETURNING id")
                    .param("owner", owner).param("name", name).query(UUID.class).single();
        }
        return jdbc.sql("""
                        INSERT INTO employer (owner_id, name, kind, verification_status, submitted_at, document_key,
                                              verified_by, verified_at)
                        VALUES (:owner, :name, 'SME', 'VERIFIED', now(), 'licence.pdf', :admin, now()) RETURNING id""")
                .param("owner", owner).param("name", name).param("admin", admin).query(UUID.class).single();
    }

    /** A confirmed account made straight in the database (sign-up's email code is tested by the identity module). */
    private Account createUser(String role) {
        String email = role.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + "@test.kaaj";
        UUID id = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role) RETURNING id""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role)
                .query(UUID.class).single();
        return new Account(id, email, null);
    }

    private Account account(String role) throws Exception {
        Account created = createUser(role);
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(created.email(), PASSWORD)))
                .andExpect(status().isOk());
        return new Account(created.id(), created.email(), session);
    }

    /** A signed-in job seeker whose profile has the home area Mirpur 10, with its map point. */
    private Account seekerAtHome() throws Exception {
        Account seeker = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "Md. Rakib Hasan", "phone": "01712345678", "homeArea": "Mirpur 10, Dhaka",
                                 "homeLatitude": %s, "homeLongitude": %s, "primaryOccupation": "driver"}"""
                                .formatted(LAT, LNG)))
                .andExpect(status().isOk());
        return seeker;
    }
}
