package app.kaaj.trust.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.TestDatabase;
import app.kaaj.job.JobContent;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M3-6 with the AI check on, through the real API and database, with a stand-in for Gemini ({@link StubReviewer}:
 * the post's English title says what it answers). A post that passes the rules waits as "Checking your post" while the
 * AI reads it after the commit; Java then publishes it, or sends it to the admin queue on HIGH risk or when the AI fails
 * ({@code kaaj.screening.when-ai-fails=REVIEW}). A post the rules flag is decided at once, without asking the AI.
 * Needs Docker Desktop; without it these tests are skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestDatabase.class, ScreeningAiFlowTests.StubConfig.class})
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.admin.email=admin@test.kaaj",
        "kaaj.admin.password=Admin@12345",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class ScreeningAiFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final Duration WAIT = Duration.ofSeconds(15);

    /** Gemini's stand-in. */
    static class StubReviewer implements ScamReviewer {
        final Set<UUID> asked = ConcurrentHashMap.newKeySet();

        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public Outcome review(JobContent post) {
            asked.add(post.id());
            return switch (post.titleEn()) {
                case "AI says high" -> Outcome.answered(new ScamAssessment(ScamAssessment.Risk.HIGH, false, false, false,
                        null, List.of("pay far above normal"), "The wage is far above normal for a helper."));
                case "AI fails" -> Outcome.failed();
                default -> Outcome.answered(new ScamAssessment(ScamAssessment.Risk.LOW, false, false, false, null,
                        List.of(), "An ordinary job post."));
            };
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubConfig {
        @Bean
        @Primary
        StubReviewer stubScamReviewer() {
            return new StubReviewer();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired StubReviewer reviewer;

    @Test
    void anHonestPostIsCheckedAfterTheSubmitAndThenPublished() throws Exception {
        MockHttpSession employer = verifiedEmployer();
        UUID id = create(employer, "Pickup driver", "Drive a pickup around Tongi.");
        await().atMost(WAIT).until(() -> "PUBLISHED".equals(row(id).get("status")));
        assertThat(reviewer.asked).contains(id);
        assertThat(caseCount(id)).isZero();
    }

    @Test
    void highRiskGoesToTheQueueWithTheAssessment() throws Exception {
        MockHttpSession employer = verifiedEmployer();
        UUID id = create(employer, "AI says high", "Helper for a shop.");
        await().atMost(WAIT).until(() -> "SCREENING_REVIEW".equals(row(id).get("status_reason")));
        assertThat(row(id).get("status")).isEqualTo("IN_REVIEW");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/employer/jobs/" + id + "/screening").session(employer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caseStatus").value("OPEN"))
                .andExpect(jsonPath("$.findings[*].code", hasItem("ai-high-risk")));
        assertThat(jdbc.sql("SELECT ai_assessment->>'risk' FROM trust_case WHERE subject_id = :id").param("id", id)
                .query(String.class).single()).isEqualTo("HIGH");
    }

    @Test
    void whenTheAiFailsAnAdminLooks() throws Exception {
        MockHttpSession employer = verifiedEmployer();
        UUID id = create(employer, "AI fails", "Helper for a shop.");
        await().atMost(WAIT).until(() -> "SCREENING_REVIEW".equals(row(id).get("status_reason")));
        assertThat(jdbc.sql("SELECT findings::text FROM trust_case WHERE subject_id = :id").param("id", id)
                .query(String.class).single()).contains("ai-unavailable");
    }

    @Test
    void theRulesDecideFirstWithoutAskingTheAi() throws Exception {
        MockHttpSession employer = verifiedEmployer();
        String body = mvc.perform(post("/api/v1/employer/jobs").param("submit", "true").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(job("Factory worker", "Registration fee 500 taka before joining.")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        Thread.sleep(500);   // the after-commit step would have run by now
        assertThat(reviewer.asked).doesNotContain(id);
    }

    // ------------------------------------------------------------------ helpers

    private UUID create(MockHttpSession employer, String title, String description) throws Exception {
        String body = mvc.perform(post("/api/v1/employer/jobs").param("submit", "true").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(job(title, description)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private Map<String, Object> row(UUID jobId) {
        return jdbc.sql("SELECT status, status_reason FROM job WHERE id = :id").param("id", jobId).query().singleRow();
    }

    private long caseCount(UUID jobId) {
        return jdbc.sql("SELECT count(*) FROM trust_case WHERE subject_id = :id").param("id", jobId)
                .query(Long.class).single();
    }

    private MockHttpSession signIn(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpSession verifiedEmployer() throws Exception {
        String email = "employer-" + UUID.randomUUID() + "@test.kaaj";
        jdbc.sql("INSERT INTO app_user (email, email_verified, password_hash, role) VALUES (:email, true, :hash, 'EMPLOYER')")
                .param("email", email).param("hash", PASSWORD_HASH).update();
        MockHttpSession employer = signIn(email, PASSWORD);
        mvc.perform(put("/api/v1/employer/profile").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "AI Check Ltd", "kind": "SME", "address": "Station Road, Tongi, Gazipur",
                                 "latitude": 23.8916, "longitude": 90.4023, "contactPerson": "Md. Karim",
                                 "contactPhone": "01712-345678", "contactEmail": "info@example.com"}"""))
                .andExpect(status().isOk());
        byte[] bytes = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        String profile = mvc.perform(multipart("/api/v1/employer/profile/document")
                        .file(new MockMultipartFile("file", "licence.pdf", "application/pdf", bytes))
                        .param("documentType", "TRADE_LICENCE").session(employer).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/admin/employers/" + JsonPath.read(profile, "$.id") + "/verification")
                        .session(signIn("admin@test.kaaj", "Admin@12345")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isOk());
        return employer;
    }

    private static String job(String title, String description) {
        return """
                {"titleBn": "%s", "titleEn": "%s", "descriptionBn": "%s", "descriptionEn": "%s",
                 "occupation": "garment-helper", "jobType": "FULL_TIME", "shift": "DAY", "hours": "08:00-16:00",
                 "openings": 1, "wageMin": 12000, "wageMax": 14000, "wagePeriod": "MONTHLY",
                 "latitude": 23.8916, "longitude": 90.4023, "areaName": "Tongi, Gazipur", "remote": false,
                 "minExperienceYears": 0, "skills": [], "requiredDocuments": []}""".formatted(title, title, description, description);
    }
}
