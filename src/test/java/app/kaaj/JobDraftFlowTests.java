package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M3-5 end to end: the job-post assistant through the real HTTP API with the real Taxonomy, on a real
 * PostgreSQL ({@link TestDatabase}). No AI key is set, so these are the template answers the employer gets when Gemini
 * is unreachable; the AI path is tested with a fake in {@code JobDraftsTest}. Same settings as {@link TrustFlowTests},
 * so both share one application context. Needs Docker Desktop; without it these tests are skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.admin.email=" + TrustFlowTests.ADMIN_EMAIL,
        "kaaj.admin.password=" + TrustFlowTests.ADMIN_PASSWORD,
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "kaaj.jobs.drafts-per-day=3",
        "kaaj.trust.reports-per-day=2",
        "spring.docker.compose.enabled=false"
})
class JobDraftFlowTests {
    static final String DRAFTS = "/api/v1/employer/jobs/drafts";
    static final String KARIM = "2 jon pickup driver lagbe, Tongi, beton 16-20 hajar, sokal 8ta theke sondha 6ta";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(TrustFlowTests.PASSWORD);

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @Test
    void mrKarimsSentenceGivesTheDraftInUnderTenSeconds() throws Exception {
        MockHttpSession karim = employerWithProfile();
        long started = System.nanoTime();
        draft(karim, KARIM, "en")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.titleBn").value("পিকআপ ড্রাইভার"))
                .andExpect(jsonPath("$.titleEn").value("Pickup driver"))
                .andExpect(jsonPath("$.occupation").value("pickup-driver"))
                .andExpect(jsonPath("$.openings").value(2))
                .andExpect(jsonPath("$.areaName").value("Tongi"))
                .andExpect(jsonPath("$.wageMin").value(16000))
                .andExpect(jsonPath("$.wageMax").value(20000))
                .andExpect(jsonPath("$.wagePeriod").value("MONTHLY"))
                .andExpect(jsonPath("$.hours").value("08:00-18:00"))
                .andExpect(jsonPath("$.descriptionEn", containsString("Tk 16,000–20,000 a month")))
                .andExpect(jsonPath("$.descriptionBn", containsString("টঙ্গী")))
                .andExpect(jsonPath("$.questions[*].code", hasItems("holiday", "overtime", "licence")))
                .andExpect(jsonPath("$.findings[*].code", hasItem("long-day")))
                .andExpect(jsonPath("$.blocked").value(false));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(10));

        // Nothing is saved: the employer still has no posts
        assertThat(jdbc.sql("SELECT count(*) FROM job j JOIN employer e ON e.id = j.employer_id JOIN app_user u"
                        + " ON u.id = e.owner_id WHERE u.email = :email")
                .param("email", karim.getAttribute("email")).query(Long.class).single()).isZero();
    }

    @Test
    void aFeeRequestIsBlockedAndABkashNumberRemoved() throws Exception {
        MockHttpSession employer = employerWithProfile();
        draft(employer, "Security guard lagbe Mirpur, beton 12000, registration fee 500 taka, bKash 01712-345678", "bn")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupation").value("security-guard"))
                .andExpect(jsonPath("$.blocked").value(true))
                .andExpect(jsonPath("$.findings[?(@.kind == 'BLOCK')].code", hasItem("money-request")))
                .andExpect(jsonPath("$.findings[?(@.kind == 'REMOVED')].code", hasItem("contact-details")))
                .andExpect(jsonPath("$.descriptionBn", not(containsString("345678"))))
                .andExpect(jsonPath("$.descriptionEn", not(containsString("345678"))));
    }

    @Test
    void onlyEmployersMayAskAndThereIsADailyLimit() throws Exception {
        draft(new MockHttpSession(), KARIM, "en").andExpect(status().isUnauthorized());
        draft(signIn(createUser("SEEKER")), KARIM, "en").andExpect(status().isForbidden());

        MockHttpSession employer = employerWithProfile();
        draft(employer, "x", "en").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("job.draft.text"));
        for (int i = 0; i < 3; i++) draft(employer, KARIM, "en").andExpect(status().isOk());   // the limit is 3 here
        draft(employer, KARIM, "bn").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("job.draft.limit"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions draft(MockHttpSession session, String text, String language) throws Exception {
        return mvc.perform(post(DRAFTS).session(session).with(csrf()).header("Accept-Language", language)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"%s\"}".formatted(text)));
    }

    private String createUser(String role) {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        jdbc.sql("INSERT INTO app_user (email, email_verified, password_hash, role) VALUES (:email, true, :hash, :role)")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).update();
        return email;
    }

    private MockHttpSession signIn(String email) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, TrustFlowTests.PASSWORD)))
                .andExpect(status().isOk());
        session.setAttribute("email", email);
        return session;
    }

    /** An employer with a saved business profile (not yet verified: the assistant doesn't need it). */
    private MockHttpSession employerWithProfile() throws Exception {
        MockHttpSession employer = signIn(createUser("EMPLOYER"));
        mvc.perform(put("/api/v1/employer/profile").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "Karim Transport", "kind": "SME", "address": "Station Road, Tongi, Gazipur",
                                 "latitude": 23.8916, "longitude": 90.4023, "contactPerson": "Md. Karim",
                                 "contactPhone": "01712-345678", "contactEmail": "info@example.com"}"""))
                .andExpect(status().isOk());
        return employer;
    }
}
