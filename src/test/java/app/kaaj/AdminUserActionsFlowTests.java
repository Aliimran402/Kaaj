package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * The rest of the admin's users page: suspending and reactivating a job seeker or employer, and changing a job seeker
 * into an employer or back, each with a reason in the audit log. The real HTTP API on a real PostgreSQL (see
 * {@link TestDatabase}); needs Docker Desktop, skipped without it. Suspending an employer's posts is in
 * {@link TrustFlowTests} and below.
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
        "spring.docker.compose.enabled=false"
})
class AdminUserActionsFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String USERS = "/api/v1/admin/users";
    static final String REASON = "Sent threatening messages to an employer";

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @Test
    void anAdminSuspendsAJobSeekerWithAReasonAndReactivatesThem() throws Exception {
        Account admin = account("ADMIN");
        Account rakib = account("SEEKER");

        // A reason is required, like a deletion's
        action(admin, rakib.id(), "suspend", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-required"));
        action(admin, rakib.id(), "suspend", "rude").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-too-short"));
        assertThat(statusOf(rakib)).isEqualTo("ACTIVE");

        action(admin, rakib.id(), "suspend", REASON).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.email").value(rakib.email()));
        assertThat(statusOf(rakib)).isEqualTo("SUSPENDED");
        assertThat(auditReason("USER_SUSPENDED", rakib)).isEqualTo(REASON);

        // Their open session ends, and they can't sign in
        mvc.perform(get("/api/v1/me").session(rakib.session())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("auth.suspended"));
        login(rakib.email()).andExpect(status().isForbidden());
        mvc.perform(get(USERS).param("role", "SEEKER").param("q", rakib.email()).session(admin.session()))
                .andExpect(jsonPath("$.items[0].status").value("SUSPENDED"));

        // Twice changes nothing
        action(admin, rakib.id(), "suspend", REASON).andExpect(status().isOk());
        assertThat(count("audit_log WHERE action = 'USER_SUSPENDED' AND target = :t", "user:" + rakib.id())).isOne();

        action(admin, rakib.id(), "reactivate", "Apologised, and the employer agreed").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(auditReason("USER_REACTIVATED", rakib)).isEqualTo("Apologised, and the employer agreed");
        login(rakib.email()).andExpect(status().isOk());
    }

    @Test
    void suspendingAnEmployerFromTheUsersPageTakesAllTheirPostsOfflineAndReactivatingGivesThemBackPaused()
            throws Exception {
        Account admin = account("ADMIN");
        Account karim = account("EMPLOYER");
        UUID business = employer(karim);
        UUID live = job(business, "PUBLISHED");
        UUID paused = job(business, "PAUSED");
        UUID draft = job(business, "DRAFT");
        Account other = account("EMPLOYER");
        UUID othersPost = job(employer(other), "PUBLISHED");
        mvc.perform(get("/api/v1/jobs/" + live)).andExpect(status().isOk());

        action(admin, karim.id(), "suspend", "Asked job seekers for a registration fee").andExpect(status().isOk());

        assertThat(jobStatus(live)).isEqualTo("BLOCKED/EMPLOYER_SUSPENDED");
        assertThat(jobStatus(paused)).isEqualTo("BLOCKED/EMPLOYER_SUSPENDED");
        assertThat(jobStatus(draft)).isEqualTo("DRAFT/null");
        assertThat(jobStatus(othersPost)).isEqualTo("PUBLISHED/null");
        mvc.perform(get("/api/v1/jobs/" + live)).andExpect(status().isNotFound());

        action(admin, karim.id(), "reactivate", "Refunded the fee and removed it from the post").andExpect(status().isOk());
        assertThat(jobStatus(live)).isEqualTo("PAUSED/null");
        assertThat(jobStatus(paused)).isEqualTo("PAUSED/null");
        assertThat(jobStatus(draft)).isEqualTo("DRAFT/null");
    }

    @Test
    void anAdminChangesAJobSeekerWithNothingYetIntoAnEmployer() throws Exception {
        Account admin = account("ADMIN");
        Account shop = account("SEEKER");

        role(admin, shop.id(), "EMPLOYER", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-required"));
        role(admin, shop.id(), "ADMIN", "Should run the office").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.role"));
        role(admin, shop.id(), "SEEKER", "Signed up by mistake").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin.user.role-same"));

        role(admin, shop.id(), "EMPLOYER", "Signed up as a job seeker by mistake").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EMPLOYER"));
        assertThat(jdbc.sql("SELECT role FROM app_user WHERE id = :id").param("id", shop.id()).query(String.class)
                .single()).isEqualTo("EMPLOYER");
        assertThat(jdbc.sql("""
                        SELECT details->>'from' || '>' || (details->>'to') || ':' || (details->>'reason')
                        FROM audit_log WHERE action = 'USER_ROLE_CHANGED' AND target = :t AND actor_id = :admin""")
                .param("t", "user:" + shop.id()).param("admin", admin.id()).query(String.class).single())
                .isEqualTo("SEEKER>EMPLOYER:Signed up as a job seeker by mistake");

        // The old session still says job seeker: it ends, and signing in again gives the new role
        mvc.perform(get("/api/v1/seeker/profile").session(shop.session())).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.role-changed"));
        Account again = signIn(shop.email());
        mvc.perform(get("/api/v1/me").session(again.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EMPLOYER"));
        mvc.perform(get("/api/v1/seeker/profile").session(again.session())).andExpect(status().isForbidden());
    }

    @Test
    void theRoleCantChangeOnceTheAccountHasDataOfItsRoleAndAdminsAreNeverChanged() throws Exception {
        Account admin = account("ADMIN");

        Account withProfile = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(withProfile.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "Md. Rakib Hasan", "phone": "01712-345678", "homeArea": "Mirpur 10, Dhaka",
                                 "primaryOccupation": "driver"}"""))
                .andExpect(status().isOk());
        role(admin, withProfile.id(), "EMPLOYER", "Signed up as a job seeker by mistake").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin.user.role-has-data"));

        Account withBusiness = account("EMPLOYER");
        employer(withBusiness);
        role(admin, withBusiness.id(), "SEEKER", "Signed up as an employer by mistake").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin.user.role-has-data"));

        Account withSavedJob = account("SEEKER");
        UUID post = job(employer(account("EMPLOYER")), "PUBLISHED");
        mvc.perform(put("/api/v1/seeker/saved-jobs/" + post).session(withSavedJob.session()).with(csrf()))
                .andExpect(status().isNoContent());
        role(admin, withSavedJob.id(), "EMPLOYER", "Signed up as a job seeker by mistake").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("admin.user.role-has-data"));

        Account otherAdmin = account("ADMIN");
        role(admin, otherAdmin.id(), "SEEKER", "Should not be an admin").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("admin.user.protected"));
        action(admin, otherAdmin.id(), "suspend", "Should not be an admin").andExpect(status().isForbidden());
        action(admin, UUID.randomUUID(), "suspend", REASON).andExpect(status().isNotFound());
        assertThat(count("audit_log WHERE action = 'USER_ROLE_CHANGED' AND target = :t", "user:" + withProfile.id()))
                .isZero();

        // Only admins reach these
        Account seeker = account("SEEKER");
        action(seeker, withProfile.id(), "suspend", REASON).andExpect(status().isForbidden());
        role(seeker, withProfile.id(), "EMPLOYER", REASON).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions action(Account admin, UUID userId, String action, String reason) throws Exception {
        String body = reason == null ? "{}" : "{\"reason\":\"%s\"}".formatted(reason);
        return mvc.perform(post(USERS + "/" + userId + "/" + action).session(admin.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions role(Account admin, UUID userId, String role, String reason) throws Exception {
        String body = reason == null ? "{\"role\":\"%s\"}".formatted(role)
                : "{\"role\":\"%s\",\"reason\":\"%s\"}".formatted(role, reason);
        return mvc.perform(put(USERS + "/" + userId + "/role").session(admin.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Account account(String role) throws Exception {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        UUID id = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role) RETURNING id""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).query(UUID.class).single();
        return new Account(id, email, signIn(email).session());
    }

    private Account signIn(String email) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
        UUID id = jdbc.sql("SELECT id FROM app_user WHERE email = :email").param("email", email)
                .query(UUID.class).single();
        return new Account(id, email, session);
    }

    private ResultActions login(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)));
    }

    private UUID employer(Account owner) {
        return jdbc.sql("""
                        INSERT INTO employer (owner_id, name, kind, verification_status)
                        VALUES (:owner, 'Karim Transport', 'SME', 'UNVERIFIED') RETURNING id""")
                .param("owner", owner.id()).query(UUID.class).single();
    }

    /** A post written straight into the database; anything but a draft was published now, for 30 days. */
    private UUID job(UUID employerId, String status) {
        boolean published = !status.equals("DRAFT");
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         hours, wage_min, wage_max, wage_period, latitude, longitude, area_name, status,
                                         published_at, expires_at)
                        VALUES (:employer, 'Driver', 'Driver', 'Work', 'Work', 'driver', '08:00-18:00', 15000, 20000,
                                'MONTHLY', 23.9, 90.4, 'Tongi', :status,
                                CASE WHEN :published THEN now() END, CASE WHEN :published THEN now() + interval '30 days' END)
                        RETURNING id""")
                .param("employer", employerId).param("status", status).param("published", published)
                .query(UUID.class).single();
    }

    private String statusOf(Account account) {
        return jdbc.sql("SELECT status FROM app_user WHERE id = :id").param("id", account.id()).query(String.class)
                .single();
    }

    private String jobStatus(UUID jobId) {
        return jdbc.sql("SELECT status || '/' || coalesce(status_reason, 'null') FROM job WHERE id = :id")
                .param("id", jobId).query(String.class).single();
    }

    private String auditReason(String action, Account target) {
        return jdbc.sql("SELECT details->>'reason' FROM audit_log WHERE action = :action AND target = :t")
                .param("action", action).param("t", "user:" + target.id()).query(String.class).single();
    }

    private long count(String fromWhere, Object param) {
        return jdbc.sql("SELECT count(*) FROM " + fromWhere).param("t", param).query(Long.class).single();
    }
}
