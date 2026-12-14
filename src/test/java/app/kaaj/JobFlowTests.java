package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobStatus;
import app.kaaj.job.JobSummary;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M2-3 end to end: the real HTTP API (sessions, CSRF, roles) on a real PostgreSQL started from
 * docker/db/Dockerfile (see {@link TestDatabase}), then a look at the rows in the database. The hourly job that closes
 * posts after 30 days runs every second here. Needs Docker Desktop running; without Docker these tests are skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.admin.email=" + JobFlowTests.ADMIN_EMAIL,
        "kaaj.admin.password=" + JobFlowTests.ADMIN_PASSWORD,
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "kaaj.jobs.expiry-cron=* * * * * *",
        "spring.docker.compose.enabled=false"
})
class JobFlowTests {
    static final String ADMIN_EMAIL = "admin@test.kaaj";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String PROFILE = "/api/v1/employer/profile";
    static final String JOBS = "/api/v1/employer/jobs";
    static final String PUBLIC = "/api/v1/jobs";
    static final Duration WAIT = Duration.ofSeconds(15);
    static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired JobDirectory directory;

    // ------------------------------------------------------------------ the whole feature

    @Test
    void aVerifiedEmployerPostsAJobAndManagesItUntilItIsReposted() throws Exception {
        Account karim = verifiedEmployer("Karim Transport");
        UUID key = UUID.randomUUID();

        // 1. Publish: wage, openings, hours, shift and place are on the post, and the 30 days start
        String created = createJob(karim, jobJson("পিকআপ ড্রাইভার"), true, key)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.titleBn").value("পিকআপ ড্রাইভার"))
                .andExpect(jsonPath("$.occupation").value("pickup-driver"))
                .andExpect(jsonPath("$.wageMin").value(15000))
                .andExpect(jsonPath("$.wageMax").value(20000))
                .andExpect(jsonPath("$.wageMonthlyMax").value(20000))
                .andExpect(jsonPath("$.openings").value(2))
                .andExpect(jsonPath("$.hours").value("08:00-18:00"))
                .andExpect(jsonPath("$.shift").value("DAY"))
                .andExpect(jsonPath("$.employer.name").value("Karim Transport"))
                .andExpect(jsonPath("$.employer.verified").value(true))
                .andExpect(jsonPath("$.allowedActions", containsInAnyOrder("EDIT", "PAUSE", "CLOSE")))
                .andReturn().getResponse().getContentAsString();
        UUID jobId = UUID.fromString(JsonPath.read(created, "$.id"));
        Map<String, Object> row = jobRow(jobId);
        assertThat(row).containsEntry("status", "PUBLISHED").containsEntry("idempotency_key", key);
        assertThat(row.get("published_at")).isNotNull();
        assertThat(jdbc.sql("SELECT expires_at - published_at = interval '30 days' FROM job WHERE id = :id")
                .param("id", jobId).query(Boolean.class).single()).isTrue();
        OffsetDateTime expires = expiresAt(jobId);

        // 2. Anyone can open a live post, without the employer's private details
        mvc.perform(get(PUBLIC + "/" + jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titleEn").value("Pickup driver"))
                .andExpect(jsonPath("$.wageMin").value(15000))
                .andExpect(jsonPath("$.employer.verified").value(true))
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.state").value("OPEN"))
                .andExpect(jsonPath("$.closedAt").value(nullValue()))
                .andExpect(jsonPath("$.employer.contactPhone").doesNotExist());
        assertThat(directory.findById(jobId)).get().satisfies(summary -> {
            assertThat(summary.status()).isEqualTo(JobStatus.PUBLISHED);
            assertThat(summary.employerVerified()).isTrue();
            assertThat(summary.requiredDocuments()).containsExactly("CERT:welder");
        });

        // 3. Pause: the post leaves search, and its page says it isn't taking applications; resume: it is back, with
        //    the same 30 days
        act(karim, jobId, "PAUSE").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.allowedActions", containsInAnyOrder("EDIT", "RESUME", "CLOSE")));
        mvc.perform(get(PUBLIC + "/" + jobId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PAUSED"));
        act(karim, jobId, "PAUSE").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("job.status.invalid-move"));
        act(karim, jobId, "RESUME").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        mvc.perform(get(PUBLIC + "/" + jobId)).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("OPEN"));

        // 4. Edit a live post: it stays live, and it can't lose its wage
        mvc.perform(updateJob(karim, jobId, jobJson("পিকআপ ড্রাইভার (রাতের শিফট)")
                        .replace("\"DAY\"", "\"NIGHT\"").replace("08:00-18:00", "20:00-06:00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.shift").value("NIGHT"))
                .andExpect(jsonPath("$.hours").value("20:00-06:00"));
        assertThat(expiresAt(jobId)).isEqualTo(expires);
        mvc.perform(updateJob(karim, jobId, jobJson("No wage").replace("\"wageMax\": 20000", "\"wageMax\": null")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.wage.required"));
        assertThat(jobRow(jobId)).containsEntry("wage_max", 20000);

        // 5. Close: out of search for good, and it can't be deleted, only reposted. Its page stays, marked closed, so
        //    saved and applied-to links still make sense (M2-1)
        act(karim, jobId, "CLOSE").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.statusReason").value("CLOSED_BY_EMPLOYER"))
                .andExpect(jsonPath("$.allowedActions", containsInAnyOrder("REPOST")));
        mvc.perform(get(PUBLIC + "/" + jobId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.wageMin").value(15000))
                .andExpect(jsonPath("$.employer.contactPhone").doesNotExist());
        mvc.perform(updateJob(karim, jobId, jobJson("Too late"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("job.not-editable"));
        mvc.perform(delete(JOBS + "/" + jobId).session(karim.session()).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("job.delete-only-drafts"));

        // 6. Repost: a new draft with the same content; published, it gets its own 30 days
        String reposted = act(karim, jobId, "REPOST").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.repostedFrom").value(jobId.toString()))
                .andExpect(jsonPath("$.shift").value("NIGHT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        UUID copyId = UUID.fromString(JsonPath.read(reposted, "$.id"));
        assertThat(copyId).isNotEqualTo(jobId);
        act(karim, copyId, "SUBMIT").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        assertThat(expiresAt(copyId)).isAfter(expires);
        assertThat(jobRow(jobId)).containsEntry("status", "CLOSED");
    }

    @Test
    void anUnverifiedEmployersPostWaitsAndGoesLiveWhenAnAdminApprovesTheBusiness() throws Exception {
        Account shop = account("EMPLOYER");

        // No business profile, no posts
        createJob(shop, jobJson("সেলসম্যান"), false, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("job.employer-profile-missing"));

        mvc.perform(saveProfile(shop, "Tongi Store")).andExpect(status().isOk());
        String created = createJob(shop, jobJson("সেলসম্যান"), true, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.awaitingVerification").value(true))
                .andExpect(jsonPath("$.statusReason").value("AWAITING_VERIFICATION"))
                .andExpect(jsonPath("$.employer.verified").value(false))
                .andReturn().getResponse().getContentAsString();
        UUID jobId = UUID.fromString(JsonPath.read(created, "$.id"));
        mvc.perform(get(PUBLIC + "/" + jobId)).andExpect(status().isNotFound());
        assertThat(jobRow(jobId).get("published_at")).isNull();

        // The admin approves the business: the waiting post is published on its own, right after
        UUID employerId = idOf(upload(shop));
        mvc.perform(decide(admin(), employerId, "{\"decision\":\"APPROVE\"}")).andExpect(status().isOk());
        await().atMost(WAIT).untilAsserted(() -> assertThat(jobRow(jobId)).containsEntry("status", "PUBLISHED"));
        mvc.perform(get(JOBS + "/" + jobId).session(shop.session()))
                .andExpect(jsonPath("$.awaitingVerification").value(false))
                .andExpect(jsonPath("$.statusReason").value(nullValue()))
                .andExpect(jsonPath("$.employer.verified").value(true));
        mvc.perform(get(PUBLIC + "/" + jobId)).andExpect(status().isOk());
    }

    @Test
    void postsCloseThirtyDaysAfterTheyWereFirstPublished() throws Exception {
        Account employer = verifiedEmployer("Ashulia Garments");
        UUID live = idOf(createJob(employer, jobJson("সেলাই অপারেটর"), true, null).andExpect(status().isCreated()));
        UUID paused = idOf(createJob(employer, jobJson("হেলপার"), true, null).andExpect(status().isCreated()));
        act(employer, paused, "PAUSE").andExpect(status().isOk());
        UUID fresh = idOf(createJob(employer, jobJson("কোয়ালিটি ইন্সপেক্টর"), true, null).andExpect(status().isCreated()));

        // 31 days ago
        jdbc.sql("""
                        UPDATE job SET published_at = now() - interval '31 days', expires_at = now() - interval '1 day'
                        WHERE id IN (:ids)""")
                .param("ids", List.of(live, paused)).update();
        // Over at once, even before the hourly job has closed it: the page says closed
        mvc.perform(get(PUBLIC + "/" + live)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());

        await().atMost(WAIT).untilAsserted(() -> {
            assertThat(jobRow(live)).containsEntry("status", "CLOSED").containsEntry("status_reason", "EXPIRED");
            assertThat(jobRow(paused)).containsEntry("status", "CLOSED").containsEntry("status_reason", "EXPIRED");
        });
        assertThat(jobRow(live).get("closed_at")).isNotNull();
        assertThat(jobRow(fresh)).containsEntry("status", "PUBLISHED");
        act(employer, live, "RESUME").andExpect(status().isConflict());
    }

    @Test
    void anEmployerChoosesTheLastDayToApplyAndCanChangeItLater() throws Exception {
        Account employer = verifiedEmployer("Gazipur Motors");
        LocalDate today = LocalDate.now(DHAKA);

        // A day that has passed, or more than 90 days away, is refused, and nothing is saved
        createJob(employer, jobJson("ড্রাইভার", today.minusDays(1)), true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.deadline.past"));
        createJob(employer, jobJson("ড্রাইভার", today.plusDays(91)), true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.deadline.too-late"))
                .andExpect(jsonPath("$.detail").value(containsString("90")));
        assertThat(jobCount(employerIdOf(employer))).isZero();

        // The post stays open until the end of its last day, in Bangladesh time, and everyone sees the date
        LocalDate lastDay = today.plusDays(10);
        UUID jobId = idOf(createJob(employer, jobJson("ড্রাইভার", lastDay), true, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.deadline").value(lastDay.toString())));
        assertThat(expiresAt(jobId).toInstant()).isEqualTo(endOfDay(lastDay));
        mvc.perform(get(PUBLIC + "/" + jobId)).andExpect(jsonPath("$.deadline").value(lastDay.toString()));

        // Changed from "My jobs", or in the form; only by the owner
        LocalDate later = today.plusDays(45);
        mvc.perform(changeDeadline(employer, jobId, "{\"deadline\":\"" + later + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.deadline").value(later.toString()));
        assertThat(expiresAt(jobId).toInstant()).isEqualTo(endOfDay(later));
        mvc.perform(changeDeadline(verifiedEmployer("Nosy Motors"), jobId, "{\"deadline\":null}"))
                .andExpect(status().isNotFound());
        mvc.perform(updateJob(employer, jobId, jobJson("ড্রাইভার", today.minusDays(2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.deadline.past"));
        mvc.perform(updateJob(employer, jobId, jobJson("ড্রাইভার", lastDay)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value(lastDay.toString()));
        assertThat(expiresAt(jobId).toInstant()).isEqualTo(endOfDay(lastDay));

        // Removed: 30 days from the first publication again
        mvc.perform(changeDeadline(employer, jobId, "{\"deadline\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value(nullValue()));
        assertThat(jdbc.sql("SELECT expires_at = published_at + interval '30 days' FROM job WHERE id = :id")
                .param("id", jobId).query(Boolean.class).single()).isTrue();

        // A post that went live 31 days ago needs a date to stay open, at most 90 days after it went live
        jdbc.sql("UPDATE job SET published_at = now() - interval '31 days' WHERE id = :id").param("id", jobId).update();
        mvc.perform(updateJob(employer, jobId, jobJson("ড্রাইভার")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.deadline.needed"));
        mvc.perform(changeDeadline(employer, jobId, "{\"deadline\":\"" + today.plusDays(60) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.deadline.too-late"));
        mvc.perform(changeDeadline(employer, jobId, "{\"deadline\":\"" + today.plusDays(59) + "\"}"))
                .andExpect(status().isOk());

        // A closed post keeps its date; the repost starts without one
        act(employer, jobId, "CLOSE").andExpect(status().isOk());
        mvc.perform(changeDeadline(employer, jobId, "{\"deadline\":\"" + later + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("job.not-editable"));
        act(employer, jobId, "REPOST")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.deadline").value(nullValue()));
    }

    @Test
    void aWaitingPostWhoseLastDayPassedStaysADraftWhenTheBusinessIsApproved() throws Exception {
        Account shop = account("EMPLOYER");
        mvc.perform(saveProfile(shop, "Mirpur Store")).andExpect(status().isOk());
        LocalDate today = LocalDate.now(DHAKA);
        UUID expired = idOf(createJob(shop, jobJson("সেলসম্যান", today.plusDays(3)), true, null)
                .andExpect(jsonPath("$.awaitingVerification").value(true)));
        UUID waiting = idOf(createJob(shop, jobJson("ক্যাশিয়ার", today.plusDays(3)), true, null)
                .andExpect(jsonPath("$.awaitingVerification").value(true)));
        // The review took too long: the first post's last day is over
        jdbc.sql("UPDATE job SET deadline = :day WHERE id = :id")
                .param("day", today.minusDays(1)).param("id", expired).update();

        UUID employerId = idOf(upload(shop));
        mvc.perform(decide(admin(), employerId, "{\"decision\":\"APPROVE\"}")).andExpect(status().isOk());
        await().atMost(WAIT).untilAsserted(() -> assertThat(jobRow(waiting)).containsEntry("status", "PUBLISHED"));
        assertThat(jobRow(expired)).containsEntry("status", "DRAFT").containsEntry("status_reason", null);
        assertThat(expiresAt(waiting).toInstant()).isEqualTo(endOfDay(today.plusDays(3)));

        // Publishing it now needs a new date
        act(shop, expired, "SUBMIT")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.deadline.past"));
        mvc.perform(changeDeadline(shop, expired, "{\"deadline\":\"" + today.plusDays(7) + "\"}"))
                .andExpect(status().isOk());
        act(shop, expired, "SUBMIT").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    // ------------------------------------------------------------------ rules

    @Test
    void retryingTheSameRequestCreatesOnePost() throws Exception {
        Account employer = verifiedEmployer("Retry Ltd");
        UUID key = UUID.randomUUID();
        UUID first = idOf(createJob(employer, jobJson("ড্রাইভার"), true, key).andExpect(status().isCreated()));
        UUID second = idOf(createJob(employer, jobJson("ড্রাইভার"), true, key).andExpect(status().isCreated()));
        assertThat(second).isEqualTo(first);
        assertThat(jdbc.sql("SELECT count(*) FROM job WHERE idempotency_key = :key").param("key", key)
                .query(Long.class).single()).isEqualTo(1L);

        Account other = verifiedEmployer("Other Ltd");
        createJob(other, jobJson("ড্রাইভার"), true, key)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("job.idempotency-key-used"));
    }

    @Test
    void anEmployerOnlySeesAndChangesTheirOwnPosts() throws Exception {
        Account owner = verifiedEmployer("Owner Ltd");
        Account other = verifiedEmployer("Nosy Ltd");
        Account seeker = account("SEEKER");
        UUID jobId = idOf(createJob(owner, jobJson("ইলেকট্রিশিয়ান"), true, null).andExpect(status().isCreated()));

        mvc.perform(get(JOBS + "/" + jobId).session(other.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("job.not-found"));
        mvc.perform(updateJob(other, jobId, jobJson("Hijacked"))).andExpect(status().isNotFound());
        act(other, jobId, "CLOSE").andExpect(status().isNotFound());
        mvc.perform(delete(JOBS + "/" + jobId).session(other.session()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get(JOBS).session(other.session()))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(jobId.toString()))));
        assertThat(jobRow(jobId)).containsEntry("status", "PUBLISHED").containsEntry("title_bn", "ইলেকট্রিশিয়ান");

        mvc.perform(get(JOBS)).andExpect(status().isUnauthorized());
        mvc.perform(get(JOBS).session(seeker.session())).andExpect(status().isForbidden());
        mvc.perform(post(JOBS).session(owner.session())   // no CSRF token
                        .contentType(MediaType.APPLICATION_JSON).content(jobJson("No token")))
                .andExpect(status().isForbidden());
    }

    @Test
    void theFormIsCheckedAndNothingIsSavedWhenItIsWrong() throws Exception {
        Account employer = verifiedEmployer("Checks Ltd");
        UUID owner = employerIdOf(employer);

        // A draft needs only a title
        createJob(employer, "{\"titleEn\": \"Cook\"}", false, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.titleBn").value("Cook"))
                .andExpect(jsonPath("$.allowedActions", containsInAnyOrder("EDIT", "SUBMIT", "DELETE")));
        long before = jobCount(owner);

        // ... but it can't go live like that; the message comes in the user's language
        createJob(employer, "{\"titleEn\": \"Cook\", \"descriptionEn\": \"Cook lunch for 40 workers\", "
                        + "\"occupation\": \"cook\"}", true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.wage.required"));
        mvc.perform(post(JOBS).param("submit", "true").session(employer.session()).with(csrf())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "bn")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobJson("বাবুর্চি").replace("\"wageMin\": 15000", "\"wageMin\": null")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("বেতনের সীমা দিন: চাকরিপ্রার্থীরা আবেদনের আগেই বেতন দেখতে পান।"));
        createJob(employer, jobJson("Cook").replace("\"wageMin\": 15000", "\"wageMin\": 25000"), true, null)
                .andExpect(jsonPath("$.code").value("job.wage.range"));
        createJob(employer, jobJson("Cook").replace("08:00-18:00", "8am-6pm"), true, null)
                .andExpect(jsonPath("$.code").value("job.hours.invalid"));
        createJob(employer, jobJson("Cook").replace("\"latitude\": 23.8916, \"longitude\": 90.4023, ", ""), true, null)
                .andExpect(jsonPath("$.code").value("job.location.required"));
        createJob(employer, jobJson("Cook").replace("pickup-driver", "astronaut"), true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.category.unknown"))
                .andExpect(jsonPath("$.detail", containsString("astronaut")));
        createJob(employer, jobJson("Cook").replace("CERT:welder", "CERT:astronaut"), true, null)
                .andExpect(jsonPath("$.code").value("job.document.unknown"));
        createJob(employer, jobJson("Cook").replace("\"openings\": 2", "\"openings\": 0"), true, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.validation"))
                .andExpect(jsonPath("$.errors.openings").exists());
        assertThat(jobCount(owner)).isEqualTo(before);

        // A remote job needs no place
        createJob(employer, jobJson("Call centre agent").replace("\"remote\": false", "\"remote\": true")
                        .replace("\"latitude\": 23.8916, \"longitude\": 90.4023, \"areaName\": \"Tongi, Gazipur\", ", ""),
                true, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.remote").value(true))
                .andExpect(jsonPath("$.latitude").value(nullValue()));

        // A daily wage is also kept as a monthly amount (× 26 working days), for search and matching
        createJob(employer, jobJson("Loader").replace("\"MONTHLY\"", "\"DAILY\"")
                        .replace("\"wageMin\": 15000, \"wageMax\": 20000", "\"wageMin\": 600, \"wageMax\": 800"), true, null)
                .andExpect(jsonPath("$.wageMonthlyMax").value(800 * 26));

        UUID draft = idOf(createJob(employer, "{\"titleBn\": \"খসড়া\"}", false, null));
        mvc.perform(patch(JOBS + "/" + draft).session(employer.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.action.required"));
        act(employer, draft, "SUBMIT").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.description.required"));
        act(employer, draft, "CLOSE").andExpect(status().isConflict());
        mvc.perform(delete(JOBS + "/" + draft).session(employer.session()).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(JOBS + "/" + draft).session(employer.session())).andExpect(status().isNotFound());
    }

    @Test
    void myJobsIsPagedNewestFirstFilteredAndCounted() throws Exception {
        Account employer = verifiedEmployer("Paging Ltd");
        List<String> made = new ArrayList<>();
        for (String title : List.of("Driver one", "Driver two", "Welder", "Driver three")) {
            made.addFirst(idOf(createJob(employer, "{\"titleEn\": \"%s\"}".formatted(title), false, null)).toString());
        }
        UUID live = idOf(createJob(employer, jobJson("Live driver"), true, null));
        made.addFirst(live.toString());

        List<String> seen = new ArrayList<>();
        String cursor = null;
        do {
            MockHttpServletRequestBuilder request = get(JOBS).param("size", "2").session(employer.session());
            if (cursor != null) request.param("cursor", cursor);
            String page = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            List<String> ids = JsonPath.read(page, "$.items[*].id");
            assertThat(ids).hasSizeLessThanOrEqualTo(2);
            seen.addAll(ids);
            cursor = JsonPath.read(page, "$.nextCursor");
        } while (cursor != null);
        assertThat(seen).containsExactlyElementsOf(made);   // newest first, no repeats, nothing skipped

        mvc.perform(get(JOBS).param("status", "PUBLISHED").session(employer.session()))
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(live.toString())));
        String search = mvc.perform(get(JOBS).param("q", "DRIVER").param("status", "DRAFT").session(employer.session()))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(search, "$.items[*].titleEn"))
                .containsExactly("Driver three", "Driver two", "Driver one");

        mvc.perform(get(JOBS + "/counts").session(employer.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.DRAFT").value(4))
                .andExpect(jsonPath("$.PUBLISHED").value(1))
                .andExpect(jsonPath("$.PAUSED").value(0))
                .andExpect(jsonPath("$.CLOSED").value(0));

        Map<UUID, JobSummary> summaries = directory.findAllById(List.of(live, UUID.fromString(made.getLast())));
        assertThat(summaries).hasSize(2);
        assertThat(summaries.get(live).openForApplications(Instant.now())).isTrue();
    }

    @Test
    void theDatabaseItselfRefusesBrokenRows() {
        assertThat(jdbc.sql("SELECT success FROM flyway_schema_history WHERE version = '230'")
                .query(Boolean.class).single()).isTrue();

        UUID owner = createUser("EMPLOYER").id();
        UUID employer = jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, 'Rows Ltd', 'SME') RETURNING id")
                .param("owner", owner).query(UUID.class).single();
        String complete = """
                INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                 hours, wage_min, wage_max, wage_period, latitude, longitude, area_name, status,
                                 published_at, expires_at, closed_at)
                VALUES (:employer, 'ড্রাইভার', 'Driver', 'কাজ', 'Work', 'driver', '08:00-18:00', %s, %s, 'MONTHLY',
                        23.9, 90.4, 'Tongi', '%s', now(), now() + interval '30 days', %s)""";

        // a published post without a wage
        assertThatThrownBy(() -> jdbc.sql(complete.formatted("NULL", "NULL", "PUBLISHED", "NULL"))
                .param("employer", employer).update()).isInstanceOf(DataIntegrityViolationException.class);
        // the lowest wage above the highest
        assertThatThrownBy(() -> jdbc.sql(complete.formatted("20000", "15000", "PUBLISHED", "NULL"))
                .param("employer", employer).update()).isInstanceOf(DataIntegrityViolationException.class);
        // closed, but not when
        assertThatThrownBy(() -> jdbc.sql(complete.formatted("15000", "20000", "CLOSED", "NULL"))
                .param("employer", employer).update()).isInstanceOf(DataIntegrityViolationException.class);
        // a status that doesn't exist
        assertThatThrownBy(() -> jdbc.sql(complete.formatted("15000", "20000", "ARCHIVED", "NULL"))
                .param("employer", employer).update()).isInstanceOf(DataIntegrityViolationException.class);
        // working hours that aren't a time range
        assertThatThrownBy(() -> jdbc.sql(complete.formatted("15000", "20000", "PUBLISHED", "NULL")
                        .replace("'08:00-18:00'", "'all day'"))
                .param("employer", employer).update()).isInstanceOf(DataIntegrityViolationException.class);
        // a draft may be incomplete, a complete post may be published
        jdbc.sql("INSERT INTO job (employer_id, title_bn, title_en) VALUES (:employer, 'খসড়া', 'Draft')")
                .param("employer", employer).update();
        assertThat(jdbc.sql(complete.formatted("15000", "20000", "PUBLISHED", "NULL"))
                .param("employer", employer).update()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ helpers

    /** A confirmed account made straight in the database (sign-up's email code is tested by the identity module). */
    private Account createUser(String role) {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        UUID id = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role) RETURNING id""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role)
                .query(UUID.class).single();
        return new Account(id, email, null);
    }

    private Account account(String role) throws Exception {
        Account created = createUser(role);
        return signIn(created.email(), PASSWORD);
    }

    private Account signIn(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk());
        UUID id = jdbc.sql("SELECT id FROM app_user WHERE email = :email").param("email", email).query(UUID.class).single();
        return new Account(id, email, session);
    }

    private Account admin() throws Exception {
        return signIn(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    /** An employer whose business an admin has approved (feature M1-3), signed in. */
    private Account verifiedEmployer(String name) throws Exception {
        Account employer = account("EMPLOYER");
        mvc.perform(saveProfile(employer, name)).andExpect(status().isOk());
        UUID employerId = idOf(upload(employer));
        mvc.perform(decide(admin(), employerId, "{\"decision\":\"APPROVE\"}")).andExpect(status().isOk());
        return employer;
    }

    private MockHttpServletRequestBuilder saveProfile(Account account, String name) {
        return put(PROFILE).session(account.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"name": "%s", "kind": "SME", "address": "Station Road, Tongi, Gazipur",
                 "latitude": 23.8916, "longitude": 90.4023, "contactPerson": "Md. Karim",
                 "contactPhone": "01712-345678", "contactEmail": "info@example.com"}""".formatted(name));
    }

    private ResultActions upload(Account account) throws Exception {
        byte[] bytes = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile pdf = new MockMultipartFile("file", "licence.pdf", "application/pdf", bytes);
        return mvc.perform(post(PROFILE + "/submit")
                .session(account.session()).with(csrf())).andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder decide(Account admin, UUID employerId, String json) {
        return post("/api/v1/admin/employers/" + employerId + "/verification").session(admin.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private ResultActions createJob(Account account, String json, boolean submit, UUID idempotencyKey) throws Exception {
        MockHttpServletRequestBuilder request = post(JOBS).param("submit", String.valueOf(submit))
                .session(account.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
        if (idempotencyKey != null) request.header("Idempotency-Key", idempotencyKey.toString());
        return mvc.perform(request);
    }

    private MockHttpServletRequestBuilder updateJob(Account account, UUID jobId, String json) {
        return put(JOBS + "/" + jobId).session(account.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private MockHttpServletRequestBuilder changeDeadline(Account account, UUID jobId, String json) {
        return put(JOBS + "/" + jobId + "/deadline").session(account.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    /** The last microsecond of a day in Bangladesh: when a post with that closing date closes. */
    private static Instant endOfDay(LocalDate day) {
        return day.plusDays(1).atStartOfDay(DHAKA).toInstant().minusNanos(1_000);
    }

    private ResultActions act(Account account, UUID jobId, String action) throws Exception {
        return mvc.perform(patch(JOBS + "/" + jobId).session(account.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"%s\"}".formatted(action)));
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private Map<String, Object> jobRow(UUID jobId) {
        return jdbc.sql("""
                        SELECT status, status_reason, title_bn, wage_max, published_at, closed_at, idempotency_key
                        FROM job WHERE id = :id""")
                .param("id", jobId).query().singleRow();
    }

    private OffsetDateTime expiresAt(UUID jobId) {
        return jdbc.sql("SELECT expires_at FROM job WHERE id = :id").param("id", jobId)
                .query(OffsetDateTime.class).single();
    }

    private UUID employerIdOf(Account account) {
        return jdbc.sql("SELECT id FROM employer WHERE owner_id = :owner").param("owner", account.id())
                .query(UUID.class).single();
    }

    private long jobCount(UUID employerId) {
        return jdbc.sql("SELECT count(*) FROM job WHERE employer_id = :employer").param("employer", employerId)
                .query(Long.class).single();
    }

    /** A complete post (everything a post that goes live needs), with the Bangla title given. */
    private static String jobJson(String titleBn) {
        return """
                {"titleBn": "%s", "titleEn": "Pickup driver",
                 "descriptionBn": "দিনে ১০ ঘণ্টা পিকআপ চালাতে হবে।", "descriptionEn": "Drive a pickup 10 hours a day.",
                 "occupation": "pickup-driver", "jobType": "FULL_TIME", "shift": "DAY", "hours": "08:00-18:00",
                 "openings": 2, "wageMin": 15000, "wageMax": 20000, "wagePeriod": "MONTHLY",
                 "latitude": 23.8916, "longitude": 90.4023, "areaName": "Tongi, Gazipur", "remote": false,
                 "minExperienceYears": 2, "skills": ["Light vehicle driving"],
                 "requiredDocuments": ["CERT:welder"]}""".formatted(titleBn);
    }

    /** The same post with a closing date. */
    private static String jobJson(String titleBn, LocalDate deadline) {
        String json = jobJson(titleBn);
        return json.substring(0, json.length() - 1) + ", \"deadline\": \"" + deadline + "\"}";
    }
}
