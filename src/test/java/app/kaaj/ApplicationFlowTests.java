package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationStatusChanged;
import app.kaaj.application.ApplicationSubmitted;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M2-2 end to end: the real HTTP API (sessions, CSRF, roles) on a real PostgreSQL started from
 * docker/db/Dockerfile (see {@link TestDatabase}), then a look at the rows. Posts are written straight into the
 * database, so these tests don't depend on how M2-3 creates them. Needs Docker Desktop; skipped without it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@RecordApplicationEvents
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "kaaj.applications.per-day=3",
        "spring.docker.compose.enabled=false"
})
class ApplicationFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String MINE = "/api/v1/seeker/applications";

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEvents events;

    // ------------------------------------------------------------------ the whole feature

    @Test
    void reviewsArePublicAnonymousAndBoundToTheHiringBusinessAndWorker() throws Exception {
        Account worker = seekerWithProfile("Worker Name");
        Account owner = account("EMPLOYER");
        UUID business = employer(owner, "River Express");
        UUID other = employer(account("EMPLOYER"), "Other");
        UUID postId = job(business, "ড্রাইভার", "PUBLISHED");
        var page = "/api/v1/businesses/" + business + "/reviews";
        var mine = "/api/v1/seeker/businesses/" + business + "/review";
        var body = """
                {"rating":4,"comment":"  The shifts matched the job post.  "}
                """;
        mvc.perform(get("/api/v1/businesses/" + other + "/reviews")).andExpect(status().isNotFound());
        job(other, "ড্রাইভার", "PUBLISHED");
        job(business, "খসড়া", "DRAFT");
        job(business, "বন্ধ", "CLOSED");
        mvc.perform(get(page)).andExpect(status().isOk()).andExpect(jsonPath("$.rating.total").value(0))
                .andExpect(jsonPath("$.business.name").value("River Express"))
                .andExpect(jsonPath("$.business.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.openings[*].id", contains(postId.toString())))
                .andExpect(jsonPath("$.business.contactPhone").doesNotExist());
        var application = idOf(apply(worker, postId));
        mvc.perform(put(mine).session(worker.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("review.hire.required"));
        decide(owner, application, "HIRED", null).andExpect(status().isOk());
        mvc.perform(put(mine).session(owner.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/seeker/businesses/" + other + "/review").session(worker.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        for (var invalid : new String[]{body.replace("4", "6"), body.replace("The shifts matched the job post.", "ok")}) {
            mvc.perform(put(mine).session(worker.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content(invalid)).andExpect(status().isBadRequest());
        }
        mvc.perform(put(mine).session(worker.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
        mvc.perform(get(page).session(worker.session())).andExpect(jsonPath("$.canReview").value(true))
                .andExpect(jsonPath("$.ownReview.comment").value("The shifts matched the job post."));
        mvc.perform(put(mine).session(worker.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("4", "3"))).andExpect(status().isNoContent());
        mvc.perform(delete(mine).session(account("SEEKER").session()).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(page)).andExpect(jsonPath("$.canReview").value(false))
                .andExpect(jsonPath("$.ownReview").doesNotExist())
                .andExpect(jsonPath("$.reviews[0].seekerId").doesNotExist())
                .andExpect(jsonPath("$.rating.total").value(1)).andExpect(jsonPath("$.rating.average").value(3));
        mvc.perform(get("/api/v1/reviews/latest")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].businessId").value(business.toString()))
                .andExpect(jsonPath("$[0].rating").value(3)).andExpect(jsonPath("$[0].seekerId").doesNotExist());
        mvc.perform(delete(mine).session(worker.session()).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(page)).andExpect(jsonPath("$.rating.total").value(0));
    }

    @Test
    void aJobSeekerAppliesTheEmployerDecidesAndTheJobSeekerFollowsEveryStep() throws Exception {
        Account rakib = seekerWithProfile("Md. Rakib Hasan");
        Account karim = account("EMPLOYER");
        UUID employerId = employer(karim, "Karim Transport");
        UUID jobId = job(employerId, "পিকআপ ড্রাইভার", "PUBLISHED");

        mvc.perform(get(MINE + "/job/" + jobId).session(rakib.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("application.not-found"));

        // 1. One click: applied with the Kaaj profile
        UUID applicationId = idOf(apply(rakib, jobId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.job.titleBn").value("পিকআপ ড্রাইভার"))
                .andExpect(jsonPath("$.job.employerName").value("Karim Transport"))
                .andExpect(jsonPath("$.job.state").value("OPEN"))
                .andExpect(jsonPath("$.canWithdraw").value(true))
                .andExpect(jsonPath("$.steps[*].status", contains("APPLIED"))));
        // A double tap is safe: the same application, nothing new
        apply(rakib, jobId).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(applicationId.toString()));
        assertThat(events.stream(ApplicationSubmitted.class)).singleElement()
                .satisfies(e -> assertThat(e.employerId()).isEqualTo(employerId));

        // 2. The employer sees the applicant, without the phone number in the list
        String applicants = "/api/v1/employer/jobs/" + jobId + "/applications";
        mvc.perform(get(applicants).session(karim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].applicant.fullName").value("Md. Rakib Hasan"))
                .andExpect(jsonPath("$.items[0].applicant.primaryOccupation").value("driver"))
                .andExpect(jsonPath("$.items[0].phone").doesNotExist());
        mvc.perform(get(applicants + "/counts").session(karim.session()))
                .andExpect(jsonPath("$.APPLIED").value(1))
                .andExpect(jsonPath("$.HIRED").value(0));

        // 3. Opening it marks it viewed and shows the phone number
        String one = "/api/v1/employer/applications/" + applicationId;
        mvc.perform(get(one).session(karim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VIEWED"))
                .andExpect(jsonPath("$.phone").value("01712345678"))
                .andExpect(jsonPath("$.allowedDecisions", contains("SHORTLISTED", "INTERVIEWED", "HIRED", "NOT_SELECTED")));

        // 4. Shortlisted with a note, then interviewed and hired
        decide(karim, applicationId, "SHORTLISTED", "Interview on Sunday, 10 am, at our Tongi office")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedDecisions", contains("INTERVIEWED", "HIRED", "NOT_SELECTED")));
        // An interview needs its date, time and place (M3-2)
        decide(karim, applicationId, "INTERVIEWED", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("application.interview.required"));
        String day = LocalDate.now(ZoneId.of("Asia/Dhaka")).plusDays(2).toString();
        decideWith(karim, applicationId, """
                {"status":"INTERVIEWED","interview":{"date":"%s","time":"10:30","place":"Karim Transport, Tongi"}}"""
                .formatted(day)).andExpect(status().isOk());
        decide(karim, applicationId, "SHORTLISTED", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.status.invalid-move"));
        decide(karim, applicationId, "HIRED", "Welcome! Start on the 1st.").andExpect(status().isOk());

        // 5. The job seeker followed every step, with the employer's notes
        mvc.perform(get(MINE).session(rakib.session()))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].status").value("HIRED"))
                .andExpect(jsonPath("$.items[0].canWithdraw").value(false))
                .andExpect(jsonPath("$.items[0].steps[*].status",
                        contains("APPLIED", "VIEWED", "SHORTLISTED", "INTERVIEWED", "HIRED")))
                .andExpect(jsonPath("$.items[0].steps[2].note").value("Interview on Sunday, 10 am, at our Tongi office"))
                .andExpect(jsonPath("$.items[0].steps[3].interview.date").value(day))
                .andExpect(jsonPath("$.items[0].steps[3].interview.time").value("10:30"))
                .andExpect(jsonPath("$.items[0].steps[3].interview.place").value("Karim Transport, Tongi"))
                .andExpect(jsonPath("$.items[0].steps[4].interview").doesNotExist());
        mvc.perform(get(MINE).param("group", "HIRED").session(rakib.session())).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(get(MINE).param("group", "ACTIVE").session(rakib.session())).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(get(MINE + "/counts").session(rakib.session())).andExpect(jsonPath("$.HIRED").value(1));
        withdraw(rakib, applicationId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.decided"));

        // 6. The rows and the events
        assertThat(jdbc.sql("SELECT status FROM job_application WHERE id = :id").param("id", applicationId)
                .query(String.class).single()).isEqualTo("HIRED");
        assertThat(jdbc.sql("SELECT count(*) FROM job_application_step WHERE application_id = :id")
                .param("id", applicationId).query(Integer.class).single()).isEqualTo(5);
        assertThat(events.stream(ApplicationStatusChanged.class).map(ApplicationStatusChanged::to)).containsExactly(
                ApplicationStatus.VIEWED, ApplicationStatus.SHORTLISTED, ApplicationStatus.INTERVIEWED,
                ApplicationStatus.HIRED);
    }

    @Test
    void aJobSeekerWithdrawsTheEmployerLosesThePhoneNumberAndTheJobSeekerCanApplyAgain() throws Exception {
        Account sumi = seekerWithProfile("Sumi Akter");
        Account employer = account("EMPLOYER");
        UUID jobId = job(employer(employer, "Ashulia Garments"), "সেলাই অপারেটর", "PUBLISHED");
        UUID applicationId = idOf(apply(sumi, jobId).andExpect(status().isCreated()));

        withdraw(sumi, applicationId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.canWithdraw").value(false))
                .andExpect(jsonPath("$.canApplyAgain").value(true));
        withdraw(sumi, applicationId).andExpect(jsonPath("$.code").value("application.already-withdrawn"));

        mvc.perform(get("/api/v1/employer/applications/" + applicationId).session(employer.session()))
                .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.allowedDecisions", hasSize(0)));
        decide(employer, applicationId, "SHORTLISTED", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.withdrawn"));

        apply(sumi, jobId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(applicationId.toString()))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.steps[*].status", contains("APPLIED", "WITHDRAWN", "APPLIED")));
    }

    // ------------------------------------------------------------------ rules

    @Test
    void onlyLivePostsTakeApplicationsAndOnlyWithAProfile() throws Exception {
        Account noProfile = account("SEEKER");
        Account seeker = seekerWithProfile("Rahim Mia");
        UUID employerId = employer(account("EMPLOYER"), "Tongi Store");
        UUID live = job(employerId, "ক্যাশিয়ার", "PUBLISHED");

        apply(noProfile, live).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.profile.missing"));
        apply(seeker, job(employerId, "খসড়া", "DRAFT")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("job.not-found"));
        apply(seeker, job(employerId, "বন্ধ", "CLOSED")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.job.closed"));
        apply(seeker, job(employerId, "বিরতি", "PAUSED")).andExpect(status().isConflict());
        UUID expired = job(employerId, "মেয়াদ শেষ", "PUBLISHED");
        jdbc.sql("UPDATE job SET published_at = now() - interval '31 days', expires_at = now() - interval '1 hour' WHERE id = :id").param("id", expired).update();
        apply(seeker, expired).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("application.job.closed"));
        apply(seeker, UUID.randomUUID()).andExpect(status().isNotFound());
        mvc.perform(post(MINE).session(seeker.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.validation"));

        // A post that closes after applying: the application stays, the job seeker can still withdraw
        UUID applicationId = idOf(apply(seeker, live).andExpect(status().isCreated()));
        jdbc.sql("UPDATE job SET status = 'CLOSED', closed_at = now() WHERE id = :id").param("id", live).update();
        mvc.perform(get(MINE + "/" + applicationId).session(seeker.session()))
                .andExpect(jsonPath("$.job.state").value("CLOSED"));
        withdraw(seeker, applicationId).andExpect(status().isOk())
                .andExpect(jsonPath("$.canApplyAgain").value(false));
    }

    @Test
    void everyoneOnlyReachesTheirOwnApplications() throws Exception {
        Account seeker = seekerWithProfile("Rakib One");
        Account otherSeeker = seekerWithProfile("Rakib Two");
        Account owner = account("EMPLOYER");
        Account otherEmployer = account("EMPLOYER");
        employer(otherEmployer, "Nosy Ltd");
        UUID jobId = job(employer(owner, "Owner Ltd"), "ড্রাইভার", "PUBLISHED");
        UUID applicationId = idOf(apply(seeker, jobId));

        mvc.perform(get(MINE)).andExpect(status().isUnauthorized());
        mvc.perform(get(MINE).session(owner.session())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/employer/jobs/" + jobId + "/applications").session(seeker.session()))
                .andExpect(status().isForbidden());
        mvc.perform(post(MINE).session(seeker.session()).contentType(MediaType.APPLICATION_JSON)   // no CSRF token
                        .content("{\"jobId\":\"" + jobId + "\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(get(MINE + "/" + applicationId).session(otherSeeker.session())).andExpect(status().isNotFound());
        withdraw(otherSeeker, applicationId).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/employer/jobs/" + jobId + "/applications").session(otherEmployer.session()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/employer/applications/" + applicationId).session(otherEmployer.session()))
                .andExpect(status().isNotFound());
        decide(otherEmployer, applicationId, "HIRED", null).andExpect(status().isNotFound());
        assertThat(jdbc.sql("SELECT status FROM job_application WHERE id = :id").param("id", applicationId)
                .query(String.class).single()).as("nobody else changed it").isEqualTo("APPLIED");
    }

    @Test
    void aJobSeekerCanApplyToThreeJobsADayInThisTest() throws Exception {
        Account busy = seekerWithProfile("Busy Seeker");
        UUID employerId = employer(account("EMPLOYER"), "Many Jobs Ltd");
        for (int i = 0; i < 3; i++) apply(busy, job(employerId, "কাজ " + i, "PUBLISHED")).andExpect(status().isCreated());
        apply(busy, job(employerId, "কাজ ৪", "PUBLISHED"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("application.too-many"))
                .andExpect(jsonPath("$.detail").value("You have applied to 3 jobs in the last 24 hours. Please try again tomorrow."));
    }

    @Test
    void theDatabaseItselfRefusesBrokenRows() {
        assertThat(jdbc.sql("SELECT success FROM flyway_schema_history WHERE version = '250'")
                .query(Boolean.class).single()).isTrue();
        UUID seeker = createUser("SEEKER").id();
        UUID jobId = job(employer(createUser("EMPLOYER"), "Rows Ltd"), "ড্রাইভার", "PUBLISHED");
        jdbc.sql("INSERT INTO job_application (job_id, seeker_id) VALUES (:job, :seeker)")
                .param("job", jobId).param("seeker", seeker).update();
        // one application per job seeker and post
        assertThatThrownBy(() -> jdbc.sql("INSERT INTO job_application (job_id, seeker_id) VALUES (:job, :seeker)")
                .param("job", jobId).param("seeker", seeker).update()).isInstanceOf(DataIntegrityViolationException.class);
        // a status that doesn't exist
        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO job_application (job_id, seeker_id, status) VALUES (:job, :other, 'ACCEPTED')""")
                .param("job", jobId).param("other", createUser("SEEKER").id()).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ------------------------------------------------------------------ helpers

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

    /** A job seeker with a saved profile (M1-2), made through its API. */
    private Account seekerWithProfile(String name) throws Exception {
        Account seeker = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "%s", "phone": "01712-345678", "homeArea": "Mirpur 10, Dhaka",
                                 "primaryOccupation": "driver", "experienceYears": 6}""".formatted(name)))
                .andExpect(status().isOk());
        return seeker;
    }

    private UUID employer(Account owner, String name) {
        return jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, :name, 'SME') RETURNING id")
                .param("owner", owner.id()).param("name", name).query(UUID.class).single();
    }

    /** A post written straight into the database: PUBLISHED and PAUSED ones are live for 30 days. */
    private UUID job(UUID employerId, String title, String status) {
        boolean wentLive = !status.equals("DRAFT");
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         hours, wage_min, wage_max, wage_period, latitude, longitude, area_name, status,
                                         published_at, expires_at, closed_at)
                        VALUES (:employer, :title, 'Driver', 'কাজ', 'Work', 'driver', '08:00-18:00', 15000, 20000, 'MONTHLY',
                                23.9, 90.4, 'Tongi', :status,
                                CASE WHEN :live THEN now() END, CASE WHEN :live THEN now() + interval '30 days' END,
                                CASE WHEN :status = 'CLOSED' THEN now() END)
                        RETURNING id""")
                .param("employer", employerId).param("title", title).param("status", status).param("live", wentLive)
                .query(UUID.class).single();
    }

    private ResultActions apply(Account seeker, UUID jobId) throws Exception {
        return mvc.perform(post(MINE).session(seeker.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en").content("{\"jobId\":\"" + jobId + "\"}"));
    }

    private ResultActions withdraw(Account seeker, UUID applicationId) throws Exception {
        return mvc.perform(post(MINE + "/" + applicationId + "/withdraw").session(seeker.session()).with(csrf()));
    }

    private ResultActions decide(Account employer, UUID applicationId, String status, String note) throws Exception {
        String body = note == null ? "{\"status\":\"%s\"}".formatted(status)
                : "{\"status\":\"%s\",\"note\":\"%s\"}".formatted(status, note);
        return mvc.perform(post("/api/v1/employer/applications/" + applicationId + "/status").session(employer.session())
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions decideWith(Account employer, UUID applicationId, String body) throws Exception {
        return mvc.perform(post("/api/v1/employer/applications/" + applicationId + "/status").session(employer.session())
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }
}
