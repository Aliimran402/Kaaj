package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Module 3 in one story, the way the demo goes (DEMO.md): the job-post assistant (M3-5) turns one sentence into a post;
 * screening (M3-6) publishes it and blocks a scam; a job seeker's profile comes from what they said (M3-3); the post
 * comes first in their "Jobs for you" (M3-1); they apply, and the employer sees the applicants ranked with the reasons
 * (M3-2); a shortlist opens a chat, with a notification and the phone number hidden (M3-4); a message asking for money
 * is reported and an admin removes it (M3-6).
 * <p>
 * Real HTTP API (sessions, CSRF) on a real PostgreSQL ({@link TestDatabase}); needs Docker Desktop, skipped without it.
 * No AI key: each AI step falls back to Kaaj's rules, as the app does when Gemini is unavailable. The AI's own quality
 * is measured by the evaluation sets (the *EvalTests classes).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.admin.email=" + ModuleThreeFlowTests.ADMIN_EMAIL,
        "kaaj.admin.password=" + ModuleThreeFlowTests.ADMIN_PASSWORD,
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class ModuleThreeFlowTests {
    static final String ADMIN_EMAIL = "admin@test.kaaj";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String JOBS = "/api/v1/employer/jobs";
    static final String CHATS = "/api/v1/conversations";
    static final String CASES = "/api/v1/admin/cases";
    static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired JsonMapper json;

    @Test
    void aPostFromOneSentenceReachesTheRightPersonWhoIsShortlistedThroughAChatKeptSafe() throws Exception {
        Account karim = verifiedEmployer("Karim Transport");
        Account admin = signIn(ADMIN_EMAIL, ADMIN_PASSWORD);

        // M3-5: one sentence becomes a draft (by the rules here, as there is no AI key), checked like a post
        String draft = mvc.perform(post(JOBS + "/drafts").session(karim.session()).with(csrf())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\": \"Need 2 pickup drivers in Tongi, Tk 16,000-20,000 a month, 8am to 4pm\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.occupation").value("pickup-driver"))
                .andExpect(jsonPath("$.openings").value(2))
                .andExpect(jsonPath("$.wageMin").value(16000))
                .andExpect(jsonPath("$.wageMax").value(20000))
                .andExpect(jsonPath("$.wagePeriod").value("MONTHLY"))
                .andExpect(jsonPath("$.hours").value("08:00-16:00"))
                .andExpect(jsonPath("$.areaName").value("Tongi"))
                .andExpect(jsonPath("$.blocked").value(false))
                .andReturn().getResponse().getContentAsString();

        // The employer keeps the draft, adds the place on the map and a skill, and submits it. M3-6: the rules find
        // nothing, so it goes live at once.
        Map<String, Object> fromDraft = json.readValue(draft, MAP);
        Map<String, Object> post = new LinkedHashMap<>();
        for (String field : List.of("titleBn", "titleEn", "descriptionBn", "descriptionEn", "occupation", "openings",
                "wageMin", "wageMax", "wagePeriod", "hours")) {
            post.put(field, fromDraft.get(field));
        }
        post.putAll(Map.of("jobType", "FULL_TIME", "shift", "DAY", "latitude", 23.8916, "longitude", 90.4023,
                "areaName", "Tongi, Gazipur", "remote", false, "minExperienceYears", 2,
                "skills", List.of("Light vehicle driving"), "requiredDocuments", List.of()));
        UUID jobId = idOf(create(karim, json.writeValueAsString(post))
                .andExpect(jsonPath("$.status").value("PUBLISHED")));
        mvc.perform(get("/api/v1/jobs/" + jobId)).andExpect(status().isOk());

        // M3-6: a post asking job seekers for money is blocked before anyone sees it, and waits in the admin's queue
        UUID scamId = idOf(create(karim, scamPost())
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.statusReason").value("SCREENING_BLOCKED")));
        mvc.perform(get("/api/v1/jobs/" + scamId)).andExpect(status().isNotFound());
        mvc.perform(get(CASES).param("status", "OPEN").session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].subjectId", hasItem(scamId.toString())));

        // M3-3: a job seeker says who they are; the suggestions (by the rules here) go into the profile
        Account rahim = account("SEEKER");
        String heard = mvc.perform(multipart("/api/v1/seeker/voice-profile")
                        .param("transcript", "My name is Rahim Uddin. I am a pickup driver with 5 years of experience. "
                                + "I live in Tongi. I want 18000 taka a month, day shift.")
                        .param("language", "en")
                        .session(rahim.session()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("RULES"))
                .andExpect(jsonPath("$.fields.fullName").value("Rahim Uddin"))
                .andExpect(jsonPath("$.fields.primaryOccupation").value("pickup-driver"))
                .andExpect(jsonPath("$.fields.experienceYears").value(5))
                .andExpect(jsonPath("$.fields.expectedWageMin").value(18000))
                .andExpect(jsonPath("$.heard", hasItem("fullName")))
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        Map<String, Object> fields = (Map<String, Object>) json.readValue(heard, MAP).get("fields");
        Map<String, Object> profile = new LinkedHashMap<>();
        for (String field : List.of("fullName", "primaryOccupation", "experienceYears", "expectedWageMin", "wagePeriod")) {
            profile.put(field, fields.get(field));
        }
        profile.putAll(Map.of("phone", "01712-345678", "homeArea", "Tongi", "homeLatitude", 23.8915,
                "homeLongitude", 90.4023, "skills", List.of("Light vehicle driving"), "jobType", "FULL_TIME",
                "shifts", List.of("DAY")));
        saveProfile(rahim, json.writeValueAsString(profile));

        // Someone who fits less (a cook far away) applies first
        Account jamal = account("SEEKER");
        saveProfile(jamal, """
                {"fullName": "Jamal Hossain", "phone": "01812-345678", "homeArea": "Sylhet", "homeLatitude": 24.8949,
                 "homeLongitude": 91.8687, "primaryOccupation": "cook", "experienceYears": 1,
                 "expectedWageMin": 30000, "wagePeriod": "MONTHLY", "shifts": ["NIGHT"]}""");
        UUID jamalApplication = idOf(apply(jamal, jobId));

        // M3-1: the post is the first of Rahim's "Jobs for you", with the reasons; the blocked one is nowhere
        mvc.perform(get("/api/v1/seeker/recommendations").session(rahim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.items[0].job.id").value(jobId.toString()))
                .andExpect(jsonPath("$.items[0].score", greaterThan(0.8)))
                .andExpect(jsonPath("$.items[0].reasons[*].code", hasItem("SKILLS_MATCH")))
                .andExpect(jsonPath("$.items[*].job.id", not(hasItem(scamId.toString()))));
        UUID rahimApplication = idOf(apply(rahim, jobId));

        // M3-2: the employer sees the best match first, with why, and can still order by who applied first
        mvc.perform(get(JOBS + "/" + jobId + "/applicants").param("sort", "match").session(karim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].applicant.fullName", contains("Rahim Uddin", "Jamal Hossain")))
                .andExpect(jsonPath("$.items[0].match.score", greaterThan(0.8)))
                .andExpect(jsonPath("$.items[0].match.matchedSkills", contains("Light vehicle driving")))
                .andExpect(jsonPath("$.items[1].match.gaps").isNotEmpty())
                .andExpect(jsonPath("$.items[0].applicant.phone").doesNotExist());
        mvc.perform(get(JOBS + "/" + jobId + "/applicants").param("sort", "applied").session(karim.session()))
                .andExpect(jsonPath("$.items[*].applicationId",
                        contains(jamalApplication.toString(), rahimApplication.toString())));

        // M3-4: the shortlist tells Rahim and opens a chat; phone numbers in it are hidden
        mvc.perform(post("/api/v1/employer/applications/" + rahimApplication + "/status").session(karim.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"SHORTLISTED\"}"))
                .andExpect(status().isOk());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> mvc.perform(get("/api/v1/notifications")
                        .session(rahim.session()))
                .andExpect(jsonPath("$.items[*].type", hasItem("APPLICATION_STATUS")))
                .andExpect(jsonPath("$.items[0].link", containsString("/messages/"))));
        UUID chatId = idOf(mvc.perform(post(CHATS).session(karim.session()).with(csrf())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationId\": \"" + rahimApplication + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otherName").value("Rahim Uddin")));
        send(karim, chatId, "You are shortlisted. Call me on 01712-999888 tomorrow.");
        UUID scamMessage = idOf(send(karim, chatId, "Pay a registration fee of Tk 500 before you start"));
        mvc.perform(get(CHATS + "/" + chatId + "/messages").session(rahim.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].body", not(containsString("01712-999888"))))
                .andExpect(jsonPath("$.items[0].masked").value(true));

        // M3-6: Rahim reports the message asking for money; an admin removes it for both of them
        mvc.perform(post("/api/v1/reports").session(rahim.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"subjectType": "MESSAGE", "subjectId": "%s", "reason": "ASKED_FOR_MONEY"}"""
                                .formatted(scamMessage)))
                .andExpect(status().isCreated());
        String queue = mvc.perform(get(CASES).param("status", "OPEN").session(admin.session()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> cases = JsonPath.read(queue, "$.items[?(@.subjectId == '" + scamMessage + "')].id");
        assertThat(cases).hasSize(1);
        mvc.perform(post(CASES + "/" + cases.getFirst() + "/decision").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"REMOVE_MESSAGE\", \"note\": \"Asked a job seeker for money\"}"))
                .andExpect(status().isOk());
        for (Account person : List.of(rahim, karim)) {
            mvc.perform(get(CHATS + "/" + chatId + "/messages").session(person.session()))
                    .andExpect(jsonPath("$.items[1].removed").value(true))
                    .andExpect(jsonPath("$.items[1].body").value(""));
        }
    }

    // ------------------------------------------------------------------ helpers

    private Account verifiedEmployer(String name) throws Exception {
        Account employer = account("EMPLOYER");
        mvc.perform(put("/api/v1/employer/profile").session(employer.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "%s", "kind": "SME", "address": "Station Road, Tongi, Gazipur",
                                 "latitude": 23.8916, "longitude": 90.4023, "contactPerson": "Md. Karim",
                                 "contactPhone": "01712-345678", "contactEmail": "info@example.com"}""".formatted(name)))
                .andExpect(status().isOk());
        byte[] bytes = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile pdf = new MockMultipartFile("file", "licence.pdf", "application/pdf", bytes);
        String business = mvc.perform(post("/api/v1/employer/profile/submit").session(employer.session()).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/admin/employers/" + JsonPath.read(business, "$.id") + "/verification")
                        .session(signIn(ADMIN_EMAIL, ADMIN_PASSWORD).session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"APPROVE\"}"))
                .andExpect(status().isOk());
        return employer;
    }

    private static String scamPost() {
        return """
                {"titleBn": "কারখানার কাজ", "titleEn": "Factory work",
                 "descriptionBn": "গাজীপুরে কারখানার কাজ।", "descriptionEn": "Factory work. Registration fee Tk 2,000 before joining.",
                 "occupation": "factory-worker", "jobType": "FULL_TIME", "shift": "DAY", "hours": "08:00-16:00",
                 "openings": 10, "wageMin": 12000, "wageMax": 14000, "wagePeriod": "MONTHLY",
                 "latitude": 23.9999, "longitude": 90.4203, "areaName": "Gazipur", "remote": false,
                 "minExperienceYears": 0, "skills": [], "requiredDocuments": []}""";
    }

    private ResultActions create(Account employer, String body) throws Exception {
        return mvc.perform(post(JOBS).param("submit", "true").session(employer.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    private void saveProfile(Account seeker, String body) throws Exception {
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    private ResultActions apply(Account seeker, UUID jobId) throws Exception {
        return mvc.perform(post("/api/v1/seeker/applications").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\": \"" + jobId + "\"}"))
                .andExpect(status().isCreated());
    }

    private ResultActions send(Account account, UUID chatId, String body) throws Exception {
        return mvc.perform(post(CHATS + "/" + chatId + "/messages").session(account.session()).with(csrf())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"%s\"}".formatted(body)))
                .andExpect(status().isCreated());
    }

    private Account account(String role) throws Exception {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role)""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).update();
        return signIn(email, PASSWORD);
    }

    private Account signIn(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)))
                .andExpect(status().isOk());
        UUID id = jdbc.sql("SELECT id FROM app_user WHERE email = :email").param("email", email).query(UUID.class).single();
        return new Account(id, email, session);
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }
}
