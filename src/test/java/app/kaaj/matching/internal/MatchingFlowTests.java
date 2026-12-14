package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.TestDatabase;
import app.kaaj.matching.NewMatchesFound;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Features M3-1 ("Jobs for you") and M3-2 (ranked applicants) end to end: the real HTTP API on a real PostgreSQL with
 * pgvector and PostGIS ({@link TestDatabase}), with {@link FakeEmbedder} in Gemini's place. Each test works in its own
 * city, more than 100 km from the others, so the travel radius keeps their posts apart. Made-up people only. Needs
 * Docker Desktop; skipped without it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestDatabase.class, FakeEmbedder.Config.class})
@Testcontainers(disabledWithoutDocker = true)
@RecordApplicationEvents
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false",
        "kaaj.matching.sweep-delay=PT1H",
        // The fake's bag-of-words similarities are lower than Gemini's
        "kaaj.matching.similarity-floor=0.2",
        "kaaj.matching.similarity-ceiling=0.9"
})
class MatchingFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String FEED = "/api/v1/seeker/recommendations";
    static final String DRIVING = "[\"Light vehicle driving\", \"Route knowledge – Dhaka\"]";

    record Account(UUID id, String email, MockHttpSession session) {}

    /** A city centre; {@link #east} gives a point that many km east of it. */
    record Place(double lat, double lng) {
        Place east(double km) {
            return new Place(lat, lng + km / (111.32 * Math.cos(Math.toRadians(lat))));
        }
    }

    static final Place TONGI = new Place(23.8915, 90.4023);
    static final Place CHATTOGRAM = new Place(22.3569, 91.7832);
    static final Place RAJSHAHI = new Place(24.3745, 88.6042);
    static final Place SYLHET = new Place(24.8949, 91.8687);
    static final Place KHULNA = new Place(22.8456, 89.5403);
    static final Place BARISHAL = new Place(22.7010, 90.3535);
    static final Place RANGPUR = new Place(25.7439, 89.2752);

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEvents events;
    @Autowired Embeddings embeddings;
    @Autowired EmbeddingStore store;
    @Autowired EmbeddingSweep sweep;
    @Autowired FakeEmbedder embedder;
    @Autowired MatchNotices notices;

    // ------------------------------------------------------------------ M3-1: "Jobs for you"

    @Test
    void rahimSeesThePickupJobFirstWithTheReasonsAndNothingHeCannotTake() throws Exception {
        Account karim = account("EMPLOYER");
        UUID business = employer(karim, "Karim Transport", true);
        UUID pickup = job(business, "pickup-driver", "Pickup driver", "{\"Light vehicle driving\",\"Heavy vehicle driving\"}",
                "{CERT:pickup-driver}", 20_000, "DAY", TONGI.east(4), 2, "PUBLISHED");
        UUID carDriver = job(business, "car-driver", "Private car driver", "{\"Light vehicle driving\"}", "{}", 18_000,
                "DAY", TONGI.east(8), null, "PUBLISHED");
        UUID cook = job(business, "cook", "Cook", "{\"Bangladeshi cooking\"}", "{}", 15_000, "DAY", TONGI.east(3), null,
                "PUBLISHED");
        UUID tooFar = job(business, "pickup-driver", "Pickup driver, Narsingdi", "{}", "{}", 22_000, "DAY",
                TONGI.east(30), null, "PUBLISHED");
        UUID heavy = job(business, "pickup-driver", "Truck driver", "{}", "{CERT:truck-driver}", 25_000, "DAY",
                TONGI.east(2), null, "PUBLISHED");
        UUID closed = job(business, "pickup-driver", "Pickup driver (filled)", "{}", "{}", 20_000, "DAY",
                TONGI.east(1), null, "CLOSED");
        UUID appliedTo = job(business, "pickup-driver", "Pickup driver, night", "{}", "{}", 20_000, "NIGHT",
                TONGI.east(1), null, "PUBLISHED");

        Account rahim = seeker("Rahim Uddin", "pickup-driver", DRIVING, 5, TONGI, 18_000, "[\"DAY\"]");
        verifiedDocument(rahim, "CERT:pickup-driver");
        apply(rahim, appliedTo).andExpect(status().isCreated());
        embeddings.refreshProfile(rahim.id());
        embeddings.refreshJobs(List.of(pickup, carDriver, cook, tooFar, heavy, closed, appliedTo));

        mvc.perform(get(FEED).session(rahim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.personalised").value(true))
                .andExpect(jsonPath("$.radiusKm").value(10))
                .andExpect(jsonPath("$.origin.source").value("HOME"))
                .andExpect(jsonPath("$.missing", empty()))
                .andExpect(jsonPath("$.items[*].job.id", contains(pickup.toString(), carDriver.toString(),
                        cook.toString())))
                .andExpect(jsonPath("$.items[0].score", greaterThan(0.8)))
                .andExpect(jsonPath("$.items[0].reasons[0].code").value("CERTIFICATE_OK"))
                .andExpect(jsonPath("$.items[0].reasons[*].code",
                        hasItems("SKILLS_MATCH", "NEAR_HOME", "WAGE_OK", "EXPERIENCE_OK", "SHIFT_OK", "VERIFIED_EMPLOYER")))
                .andExpect(jsonPath("$.items[0].reasons[?(@.code == 'SKILLS_MATCH')].values.matched", contains(1)))
                .andExpect(jsonPath("$.items[0].reasons[?(@.code == 'SKILLS_MATCH')].values.asked", contains(2)))
                .andExpect(jsonPath("$.items[0].reasons[?(@.code == 'NEAR_HOME')].values.km", contains(4.0)))
                .andExpect(jsonPath("$.items[0].job.distanceKm").value(4.0))
                .andExpect(jsonPath("$.items[0].job.employer.verified").value(true))
                .andExpect(jsonPath("$.items[2].score", lessThan(0.6)))
                // The truck driver's post asks for a heavy licence Rahim hasn't verified
                .andExpect(jsonPath("$.needDocuments").value(1))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void aJobSeekerChoosesHowFarTheyWillTravel() throws Exception {
        UUID business = employer(account("EMPLOYER"), "Port City Movers", false);
        UUID near = job(business, "driver", "Driver", "{}", "{}", 16_000, "DAY", CHATTOGRAM.east(3), null, "PUBLISHED");
        UUID far = job(business, "driver", "Driver, Patiya", "{}", "{}", 16_000, "DAY", CHATTOGRAM.east(25), null,
                "PUBLISHED");
        Account shirin = seeker("Shirin Akter", "driver", "[]", 3, CHATTOGRAM, 15_000, "[]");

        mvc.perform(get(FEED).session(shirin.session()))
                .andExpect(jsonPath("$.items[*].job.id", contains(near.toString())));

        radius(shirin, "{\"radiusKm\": 30}").andExpect(status().isOk()).andExpect(jsonPath("$.radiusKm").value(30));
        mvc.perform(get(FEED).session(shirin.session()))
                .andExpect(jsonPath("$.radiusKm").value(30))
                .andExpect(jsonPath("$.items[*].job.id", contains(near.toString(), far.toString())));

        radius(shirin, "{\"radiusKm\": 0}").andExpect(status().isBadRequest());
        radius(shirin, "{\"radiusKm\": 101}").andExpect(status().isBadRequest());
        radius(shirin, "{}").andExpect(status().isBadRequest());
        assertThat(jdbc.sql("SELECT travel_radius_km FROM match_preference WHERE user_id = :id")
                .param("id", shirin.id()).query(Integer.class).single()).isEqualTo(30);
    }

    @Test
    void withoutAProfileThereIsNoFeedAndItSaysWhatToAdd() throws Exception {
        Account newcomer = account("SEEKER");
        mvc.perform(get(FEED).session(newcomer.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.items", empty()))
                .andExpect(jsonPath("$.missing", contains("PROFILE")));

        // A bare profile works, and the feed lists what would make it better
        Account bare = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(bare.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "Jamal Hossain", "phone": "01812-345678", "homeArea": "Somewhere",
                                 "primaryOccupation": "cook"}"""))
                .andExpect(status().isOk());
        mvc.perform(get(FEED).session(bare.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.origin").doesNotExist())
                .andExpect(jsonPath("$.missing", contains("HOME_AREA", "SKILLS", "EXPECTED_WAGE", "SHIFTS")));
    }

    @Test
    void onlyJobSeekersHaveAFeed() throws Exception {
        Account karim = account("EMPLOYER");
        mvc.perform(get(FEED).session(karim.session())).andExpect(status().isForbidden());
        mvc.perform(get(FEED)).andExpect(status().isUnauthorized());
        mvc.perform(put(FEED + "/radius").session(karim.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"radiusKm\": 5}")).andExpect(status().isForbidden());
    }

    @Test
    void thePagesWalkThroughOneRankingWithoutRepeats() throws Exception {
        UUID business = employer(account("EMPLOYER"), "Rajshahi Silk", false);
        List<UUID> posts = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            posts.add(job(business, "sewing-operator", "Sewing operator " + i, "{\"Overlock machine\"}", "{}",
                    12_000 + i * 100, "DAY", RAJSHAHI.east(0.2 * i), null, "PUBLISHED"));
        }
        Account mina = seeker("Mina Khatun", "sewing-operator", "[\"Overlock machine\"]", 2, RAJSHAHI, 12_000,
                "[\"DAY\"]");

        String first = mvc.perform(get(FEED).session(mina.session()))
                .andExpect(jsonPath("$.items", hasSize(20)))
                .andExpect(jsonPath("$.nextCursor").isString())
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(first, "$.nextCursor");
        String second = mvc.perform(get(FEED).param("cursor", cursor).session(mina.session()))
                .andExpect(jsonPath("$.items", hasSize(5)))
                .andExpect(jsonPath("$.nextCursor").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        Set<String> seen = new HashSet<>(JsonPath.<List<String>>read(first, "$.items[*].job.id"));
        seen.addAll(JsonPath.<List<String>>read(second, "$.items[*].job.id"));
        assertThat(seen).hasSize(25).containsAll(posts.stream().map(UUID::toString).toList());

        mvc.perform(get(FEED).param("cursor", "not-a-cursor").session(mina.session())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.bad-cursor"));
    }

    @Test
    void aNewPostIsAnnouncedOnceToTheJobSeekersItSuits() throws Exception {
        Account rahim = seeker("Abdur Rahim", "pickup-driver", DRIVING, 5, SYLHET, 18_000, "[\"DAY\"]");
        verifiedDocument(rahim, "CERT:pickup-driver");
        Account cook = seeker("Rina Begum", "cook", "[\"Bangladeshi cooking\"]", 4, SYLHET.east(1), 12_000, "[\"DAY\"]");
        Account farAway = seeker("Kamal Hossain", "pickup-driver", DRIVING, 5, SYLHET.east(50), 18_000, "[\"DAY\"]");
        verifiedDocument(farAway, "CERT:pickup-driver");
        for (Account person : List.of(rahim, cook, farAway)) embeddings.refreshProfile(person.id());

        UUID business = employer(account("EMPLOYER"), "Sylhet Tea Transport", true);
        UUID post = job(business, "pickup-driver", "Pickup driver", "{\"Light vehicle driving\"}", "{CERT:pickup-driver}",
                20_000, "DAY", SYLHET.east(3), 2, "PUBLISHED");

        assertThat(embeddings.refreshJob(post)).isEqualTo(Embeddings.Outcome.EMBEDDED);
        assertThat(events.stream(NewMatchesFound.class)).singleElement().satisfies(found -> {
            assertThat(found.jobId()).isEqualTo(post);
            assertThat(found.seekerUserIds()).containsExactly(rahim.id());
        });
        assertThat(jdbc.sql("SELECT user_id FROM match_notice WHERE job_id = :job").param("job", post)
                .query(UUID.class).list()).containsExactly(rahim.id());

        // The same text again: nothing is sent to the embedder and nobody is told twice
        int calls = embedder.calls.get();
        assertThat(embeddings.refreshJob(post)).isEqualTo(Embeddings.Outcome.UNCHANGED);
        assertThat(embedder.calls.get()).isEqualTo(calls);
        assertThat(events.stream(NewMatchesFound.class)).hasSize(1);

        // At most three new posts a day for one person
        List<UUID> told = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            UUID another = job(business, "pickup-driver", "Pickup driver " + i, "{}", "{}", 20_000, "DAY",
                    SYLHET.east(2), null, "PUBLISHED");
            told.addAll(notices.record(another, List.of(new MatchNotices.Pick(cook.id(), 0.9)), Instant.now(), 3));
        }
        assertThat(told).containsExactly(cook.id(), cook.id(), cook.id());
    }

    // ------------------------------------------------------------------ M3-2: ranked applicants

    @Test
    void karimSeesRahimFirstAmongHisApplicantsWithReasonsAndGaps() throws Exception {
        Account karim = account("EMPLOYER");
        UUID business = employer(karim, "Khulna Fish Transport", true);
        UUID post = job(business, "pickup-driver", "Pickup driver", "{\"Light vehicle driving\",\"Heavy vehicle driving\"}",
                "{CERT:pickup-driver}", 20_000, "DAY", KHULNA.east(4), 2, "PUBLISHED");

        // Everyone applies; Rahim last, so "best match" and "applied first" differ
        Account sumon = seeker("Sumon Ali", "cook", "[\"Bangladeshi cooking\"]", 1, KHULNA.east(40), 25_000,
                "[\"NIGHT\"]");
        Account babul = seeker("Babul Mia", "car-driver", "[\"Light vehicle driving\"]", 2, KHULNA.east(6), 18_000,
                "[\"DAY\"]");
        Account mina = seeker("Mina Akter", "pickup-driver", DRIVING, 3, KHULNA, 18_000, "[\"DAY\"]");
        Account rahim = seeker("Rahim Uddin", "pickup-driver", DRIVING, 5, KHULNA, 18_000, "[\"DAY\"]");
        verifiedDocument(rahim, "CERT:pickup-driver");
        UUID sumonApplication = idOf(apply(sumon, post).andExpect(status().isCreated()));
        idOf(apply(babul, post).andExpect(status().isCreated()));
        UUID minaApplication = idOf(apply(mina, post).andExpect(status().isCreated()));
        UUID rahimApplication = idOf(apply(rahim, post).andExpect(status().isCreated()));
        mvc.perform(post("/api/v1/seeker/applications/" + minaApplication + "/withdraw").session(mina.session())
                .with(csrf())).andExpect(status().isOk());
        for (Account person : List.of(sumon, babul, mina, rahim)) embeddings.refreshProfile(person.id());
        embeddings.refreshJob(post);

        String applicants = "/api/v1/employer/jobs/" + post + "/applicants";
        mvc.perform(get(applicants).session(karim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(post.toString()))
                .andExpect(jsonPath("$.sort").value("MATCH"))
                .andExpect(jsonPath("$.items[*].displayName",
                        contains("Rahim Uddin", "Babul Mia", "Sumon Ali", "Mina Akter")))
                .andExpect(jsonPath("$.items[0].applicationId").value(rahimApplication.toString()))
                .andExpect(jsonPath("$.items[0].match.score", greaterThan(0.8)))
                .andExpect(jsonPath("$.items[0].match.reasons[0].code").value("CERTIFICATE_OK"))
                .andExpect(jsonPath("$.items[0].match.matchedSkills", contains("Light vehicle driving")))
                .andExpect(jsonPath("$.items[0].match.gaps[*].code", contains("MISSING_SKILL")))
                .andExpect(jsonPath("$.items[0].badges[0].codes", contains("CERT:pickup-driver")))
                .andExpect(jsonPath("$.items[0].applicant.fullName").value("Rahim Uddin"))
                .andExpect(jsonPath("$.items[0].applicant.phone").doesNotExist())
                .andExpect(jsonPath("$.items[2].match.gaps[*].code",
                        hasItems("MISSING_DOCUMENT", "LESS_EXPERIENCE", "BEYOND_RADIUS", "WAGE_ABOVE_OFFER",
                                "SHIFT_MISMATCH")))
                // Withdrawn: only that they withdrew, last
                .andExpect(jsonPath("$.items[3].status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.items[3].match").doesNotExist())
                .andExpect(jsonPath("$.items[3].applicant").doesNotExist())
                .andExpect(jsonPath("$.items[3].badges", empty()));

        mvc.perform(get(applicants).param("sort", "applied").session(karim.session()))
                .andExpect(jsonPath("$.sort").value("APPLIED"))
                .andExpect(jsonPath("$.items[0].applicationId").value(sumonApplication.toString()));
        mvc.perform(get(applicants).param("status", "WITHDRAWN").session(karim.session()))
                .andExpect(jsonPath("$.items[*].displayName", contains("Mina Akter")));
        mvc.perform(get(applicants).param("sort", "luck").session(karim.session())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("matching.sort.invalid"));

        // One applicant's match, for the applicant page; reading it doesn't mark the application viewed
        mvc.perform(get("/api/v1/employer/applications/" + rahimApplication + "/match").session(karim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.match.reasons[*].code", hasItems("CERTIFICATE_OK", "EXPERIENCE_OK", "NEAR_HOME")))
                .andExpect(jsonPath("$.match.reasons[?(@.code == 'EXPERIENCE_OK')].values.years", contains(5)))
                .andExpect(jsonPath("$.match.gaps[0].values.skill").value("Heavy vehicle driving"));

        // The decisions stay with the application module, and the list follows them
        mvc.perform(get("/api/v1/employer/applications/" + rahimApplication).session(karim.session()))
                .andExpect(jsonPath("$.status").value("VIEWED"));
        mvc.perform(post("/api/v1/employer/applications/" + rahimApplication + "/status").session(karim.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(applicants).session(karim.session()))
                .andExpect(jsonPath("$.items[0].status").value("SHORTLISTED"));
    }

    @Test
    void anotherEmployerCannotSeeOrRankTheseApplicants() throws Exception {
        Account karim = account("EMPLOYER");
        UUID post = job(employer(karim, "Karim Transport", false), "driver", "Driver", "{}", "{}", 16_000, "DAY",
                RANGPUR, null, "PUBLISHED");
        Account rahim = seeker("Rahim Uddin", "driver", "[]", 5, RANGPUR, null, "[]");
        UUID application = idOf(apply(rahim, post).andExpect(status().isCreated()));

        Account other = account("EMPLOYER");
        employer(other, "Other Business", false);
        mvc.perform(get("/api/v1/employer/jobs/" + post + "/applicants").session(other.session())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("job.not-found"));
        mvc.perform(get("/api/v1/employer/applications/" + application + "/match").session(other.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("application.not-found"));
        // An employer without a business profile, and a job seeker
        mvc.perform(get("/api/v1/employer/jobs/" + post + "/applicants").session(account("EMPLOYER").session()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/employer/jobs/" + post + "/applicants").session(rahim.session()))
                .andExpect(status().isForbidden());
        // Karim himself sees his applicant, scored without vectors (none were made in this test)
        mvc.perform(get("/api/v1/employer/jobs/" + post + "/applicants").session(karim.session()))
                .andExpect(jsonPath("$.items[0].match.score").isNumber());
    }

    // ------------------------------------------------------------------ the vectors

    @Test
    void vectorsAreStoredAndComparedByCosineSimilarity() throws Exception {
        UUID post = job(employer(account("EMPLOYER"), "Barishal Launch Co", false), "driver", "Driver", "{}", "{}",
                16_000, "DAY", BARISHAL, null, "PUBLISHED");
        Account close = seeker("Close One", "driver", "[]", 1, BARISHAL, null, "[]");
        Account opposite = seeker("Other Work", "cook", "[]", 1, BARISHAL, null, "[]");
        Account between = seeker("In Between", "driver", "[]", 1, BARISHAL, null, "[]");
        // Let the ProfileUpdated listener finish first, or its own vector could replace a hand-made one
        for (Account person : List.of(close, opposite, between)) {
            await().atMost(Duration.ofSeconds(10)).until(() -> store.hasProfile(person.id(), FakeEmbedder.MODEL));
        }
        String model = "hand-made";
        Instant now = Instant.now();
        assertThat(store.saveJob(post, model, "h0", unit(1, 0), now)).isTrue();
        assertThat(store.saveProfile(close.id(), model, "h1", unit(0.9, 0.1), now)).isTrue();
        assertThat(store.saveProfile(opposite.id(), model, "h2", unit(0, 1), now)).isTrue();
        assertThat(store.saveProfile(between.id(), model, "h3", unit(0.6, 0.4), now)).isTrue();

        Map<UUID, Double> similarity = store.similarities(post, List.of(close.id(), opposite.id(), between.id()), model);
        assertThat(similarity.get(close.id())).isCloseTo(0.994, within(0.01));
        assertThat(similarity.get(between.id())).isCloseTo(0.832, within(0.01));
        assertThat(similarity.get(opposite.id())).isCloseTo(0.0, within(0.01));
        assertThat(store.nearestProfiles(unit(1, 0), model, 10)).extracting(EmbeddingStore.Near::userId)
                .containsExactly(close.id(), between.id(), opposite.id());
        assertThat(store.profile(close.id())).contains(new EmbeddingStore.Stored(model, "h1"));
        assertThat(store.hasProfile(close.id(), model)).isTrue();
        assertThat(store.hasProfile(close.id(), "another-model")).isFalse();
        // Saving again replaces the vector; a profile that doesn't exist is refused quietly
        assertThat(store.saveProfile(close.id(), model, "h1b", unit(0, 1), now)).isTrue();
        assertThat(store.similarities(post, List.of(close.id()), model).get(close.id())).isCloseTo(0.0, within(0.01));
        assertThat(store.saveProfile(UUID.randomUUID(), model, "h", unit(1, 0), now)).isFalse();
        // Vectors of another model don't compare
        assertThat(store.similarities(post, List.of(close.id()), FakeEmbedder.MODEL)).isEmpty();
    }

    @Test
    void aProfileIsEmbeddedAgainOnlyWhenItsTextChangesAndTheSweepCatchesUp() throws Exception {
        Account person = seeker("Nasima Akter", "sewing-operator", "[\"Overlock machine\"]", 2, RANGPUR.east(200), null,
                "[]");
        await().atMost(Duration.ofSeconds(10)).until(() -> store.hasProfile(person.id(), FakeEmbedder.MODEL));
        String hash = store.profile(person.id()).orElseThrow().textHash();
        int calls = embedder.calls.get();
        assertThat(embeddings.refreshProfile(person.id())).isEqualTo(Embeddings.Outcome.UNCHANGED);
        assertThat(embedder.calls.get()).as("nothing sent for the same text").isEqualTo(calls);

        // A new skill: the ProfileUpdated listener embeds it again after the commit
        putProfile(person, "Nasima Akter", "sewing-operator", "[\"Overlock machine\", \"Single needle machine\"]", 2,
                RANGPUR.east(200), null, "[]");
        await().atMost(Duration.ofSeconds(10))
                .until(() -> !store.profile(person.id()).orElseThrow().textHash().equals(hash));

        // Gemini down: the change waits, and the sweep embeds it once Gemini answers again
        String before = store.profile(person.id()).orElseThrow().textHash();
        embedder.failing = true;
        try {
            putProfile(person, "Nasima Akter", "sewing-operator", "[\"Overlock machine\"]", 7, RANGPUR.east(200), null,
                    "[]");
            assertThat(embeddings.refreshProfile(person.id())).isEqualTo(Embeddings.Outcome.FAILED);
            assertThat(store.staleProfiles(FakeEmbedder.MODEL, 1000)).contains(person.id());
        } finally {
            embedder.failing = false;
        }
        sweep.sweep();
        assertThat(store.profile(person.id()).orElseThrow().textHash()).isNotEqualTo(before);
        assertThat(store.staleProfiles(FakeEmbedder.MODEL, 1000)).doesNotContain(person.id());
    }

    // ------------------------------------------------------------------ helpers

    private static float[] unit(double x, double y) {
        float[] vector = new float[Embedder.DIMENSIONS];
        vector[0] = (float) x;
        vector[1] = (float) y;
        return Vectors.unit(vector);
    }

    private Account createUser(String role) {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        UUID id = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role) RETURNING id""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).query(UUID.class).single();
        return new Account(id, email, null);
    }

    private Account account(String role) throws Exception {
        Account created = createUser(role);
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(created.email(), PASSWORD)))
                .andExpect(status().isOk());
        return new Account(created.id(), created.email(), session);
    }

    /** A job seeker with a profile saved through the API (M1-2). */
    private Account seeker(String name, String occupation, String skills, int years, Place home, Integer expected,
                           String shifts) throws Exception {
        Account seeker = account("SEEKER");
        putProfile(seeker, name, occupation, skills, years, home, expected, shifts);
        return seeker;
    }

    private void putProfile(Account seeker, String name, String occupation, String skills, int years, Place home,
                            Integer expected, String shifts) throws Exception {
        String body = """
                {"fullName": "%s", "phone": "01712-345678", "homeArea": "Test area", "homeLatitude": %s,
                 "homeLongitude": %s, "primaryOccupation": "%s", "skills": %s, "experienceYears": %d,
                 "expectedWageMin": %s, "wagePeriod": %s, "jobType": "FULL_TIME", "shifts": %s}"""
                .formatted(name, home.lat(), home.lng(), occupation, skills, years,
                        expected == null ? "null" : expected, expected == null ? "null" : "\"MONTHLY\"", shifts);
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    /** A verified licence or certificate (M1-1), written straight into the database. */
    private void verifiedDocument(Account seeker, String code) {
        jdbc.sql("""
                        INSERT INTO seeker_document (user_id, doc_type, codes, status, checked_at, expires_on)
                        VALUES (:user, 'PRIVATE_TRAINING_CERT', CAST(:codes AS text[]), 'VERIFIED', now(),
                                current_date + 365)""")
                .param("user", seeker.id()).param("codes", "{" + code + "}").update();
    }

    private UUID employer(Account owner, String name, boolean verified) {
        UUID id = jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, :name, 'SME') RETURNING id")
                .param("owner", owner.id()).param("name", name).query(UUID.class).single();
        if (verified) {
            jdbc.sql("""
                            UPDATE employer SET verification_status = 'VERIFIED', submitted_at = now(),
                                                verified_by = :owner, verified_at = now()
                            WHERE id = :id""")
                    .param("owner", owner.id()).param("id", id).update();
        }
        return id;
    }

    /** A post written straight into the database, live for 30 days unless CLOSED. */
    private UUID job(UUID employerId, String occupation, String title, String skills, String documents, int monthlyMax,
                     String shift, Place place, Integer years, String status) {
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         job_type, shift, hours, wage_min, wage_max, wage_period, wage_monthly_max,
                                         latitude, longitude, area_name, skills, required_documents, min_experience_years,
                                         status, published_at, expires_at, closed_at)
                        VALUES (:employer, :title, :title, 'কাজের বিবরণ', 'About the work', :occupation, 'FULL_TIME',
                                :shift, '08:00-18:00', :min, :max, 'MONTHLY', :max, :lat, :lng, 'Test area',
                                CAST(:skills AS text[]), CAST(:documents AS text[]), :years, :status, now(),
                                now() + interval '30 days', CASE WHEN :status = 'CLOSED' THEN now() END)
                        RETURNING id""")
                .param("employer", employerId).param("title", title).param("occupation", occupation)
                .param("shift", shift).param("min", monthlyMax - 4_000).param("max", monthlyMax)
                .param("lat", place.lat()).param("lng", place.lng()).param("skills", skills)
                .param("documents", documents).param("years", years).param("status", status)
                .query(UUID.class).single();
    }

    private ResultActions apply(Account seeker, UUID jobId) throws Exception {
        return mvc.perform(post("/api/v1/seeker/applications").session(seeker.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":\"" + jobId + "\"}"));
    }

    private ResultActions radius(Account seeker, String body) throws Exception {
        return mvc.perform(put(FEED + "/radius").session(seeker.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }
}
