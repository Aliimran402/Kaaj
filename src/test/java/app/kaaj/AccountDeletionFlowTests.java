package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.imageio.ImageIO;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.Role;
import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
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
 * An admin deletes a job seeker's or an employer's account, and everything that belongs to it goes with it: the real
 * HTTP API on a real PostgreSQL (see {@link TestDatabase}), then a look at the rows and the stored files. Needs Docker
 * Desktop; skipped without it.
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
        "spring.docker.compose.enabled=false"
})
class AccountDeletionFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String USERS = "/api/v1/admin/users";

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired FileStore files;
    @Autowired ApplicationEvents events;

    @Test
    void deletingAnEmployerRemovesTheirBusinessTheirPostsAndTheApplicationsToThem() throws Exception {
        Account admin = account("ADMIN");
        Account karim = account("EMPLOYER");
        String licence = files.store(FileKind.DOCUMENT, pdf(), "licence.pdf").key();
        UUID karimBusiness = employer(karim, "Karim Transport", licence);
        UUID post = job(karimBusiness, "PUBLISHED", null);
        UUID repost = job(karimBusiness, "DRAFT", post);
        audit(admin, "employer:" + karimBusiness);

        // Someone else's post, and a job seeker who applied to and saved Karim's post
        Account other = account("EMPLOYER");
        UUID otherPost = job(employer(other, "Other Business", null), "PUBLISHED", null);
        Account rakib = seekerWithProfile("Md. Rakib Hasan");
        apply(rakib, post).andExpect(status().isCreated());
        apply(rakib, otherPost).andExpect(status().isCreated());
        save(rakib, post);
        jobVector(post);
        notice(rakib, post);
        UUID karimsChat = chat(karim, rakib, post);

        deleteUser(admin, karim.id()).andExpect(status().isNoContent());

        assertThat(count("app_user WHERE id = :id", karim.id())).isZero();
        assertThat(count("employer WHERE id = :id", karimBusiness)).isZero();
        assertThat(count("job WHERE id IN (:id)", java.util.List.of(post, repost))).isZero();
        assertThat(count("job_application WHERE job_id = :id", post)).isZero();
        assertThat(count("saved_job WHERE job_id = :id", post)).isZero();
        assertThat(count("job_embedding WHERE job_id = :id", post)).isZero();
        assertThat(count("match_notice WHERE job_id = :id", post)).isZero();
        assertThat(count("conversation WHERE id = :id", karimsChat)).isZero();
        assertThat(count("message WHERE conversation_id = :id", karimsChat)).isZero();
        assertThat(count("notification WHERE user_id = :id", karim.id())).isZero();
        assertThat(count("audit_log WHERE target = :id", "employer:" + karimBusiness)).isZero();
        assertThat(files.open(licence)).isEmpty();
        assertThat(jdbc.sql("SELECT details->>'role' FROM audit_log WHERE action = 'USER_DELETED' AND target = :t")
                .param("t", "user:" + karim.id()).query(String.class).single()).isEqualTo("EMPLOYER");
        assertThat(jdbc.sql("SELECT details->>'reason' FROM audit_log WHERE action = 'USER_DELETED' AND target = :t")
                .param("t", "user:" + karim.id()).query(String.class).single()).isEqualTo(REASON);
        assertThat(jdbc.sql("SELECT actor_id FROM audit_log WHERE action = 'USER_DELETED' AND target = :t")
                .param("t", "user:" + karim.id()).query(UUID.class).single()).isEqualTo(admin.id());
        // The block is in the same row: its length and end, and a hash of the email instead of the email
        String details = jdbc.sql("SELECT details::text FROM audit_log WHERE action = 'USER_DELETED' AND target = :t")
                .param("t", "user:" + karim.id()).query(String.class).single();
        assertThat(details).contains("\"blockSeconds\": 60", "\"blockedUntil\"", "\"emailKey\"")
                .doesNotContain(karim.email());
        assertThat(events.stream(AccountDeleted.class)).singleElement()
                .satisfies(e -> assertThat(e.role()).isEqualTo(Role.EMPLOYER));

        // Everyone else keeps what is theirs
        assertThat(count("job WHERE id = :id", otherPost)).isOne();
        assertThat(count("job_application WHERE seeker_id = :id", rakib.id())).isOne();
        assertThat(count("app_user WHERE id = :id", rakib.id())).isOne();
        assertThat(count("notification WHERE type = 'MESSAGE' AND user_id = :id", rakib.id())).isOne();

        // Karim's open session ends at the next request
        mvc.perform(get("/api/v1/employer/profile").session(karim.session())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").session(karim.session())).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingAnAccountRemovesTheModerationCasesAboutItsPostsAndTheReportsItSent() throws Exception {
        Account admin = account("ADMIN");
        Account karim = account("EMPLOYER");
        UUID karimPost = job(employer(karim, "Karim Transport", null), "PUBLISHED", null);
        Account other = account("EMPLOYER");
        UUID otherPost = job(employer(other, "Other Business", null), "PUBLISHED", null);
        Account rakib = account("SEEKER");
        Account mina = account("SEEKER");

        // An open and a decided case about Karim's post; an open case about the other post, which two people reported
        UUID karimOpen = trustCase(karimPost, "OPEN", null);
        trustCase(karimPost, "DISMISSED", admin.id());
        report(karimOpen, rakib, karimPost);
        UUID otherOpen = trustCase(otherPost, "OPEN", null);
        report(otherOpen, rakib, otherPost);
        report(otherOpen, mina, otherPost);

        deleteUser(admin, karim.id()).andExpect(status().isNoContent());

        // Karim's cases go with his posts: none is left in the queue that could never be decided
        assertThat(count("trust_case WHERE subject_id = :id", karimPost)).isZero();
        assertThat(count("report WHERE subject_id = :id", karimPost)).isZero();
        mvc.perform(get("/api/v1/admin/cases/" + karimOpen).session(admin.session())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("case.not-found"));
        mvc.perform(get("/api/v1/admin/cases/" + otherOpen).session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportCount").value(2));

        // A job seeker's reports go with their account, and the case counts one report less
        deleteUser(admin, rakib.id()).andExpect(status().isNoContent());
        assertThat(count("report WHERE reporter_id = :id", rakib.id())).isZero();
        mvc.perform(get("/api/v1/admin/cases/" + otherOpen).session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportCount").value(1));
    }

    @Test
    void deletingAJobSeekerRemovesTheirProfilePhotoDocumentsApplicationsAndSavedJobs() throws Exception {
        Account admin = account("ADMIN");
        Account rakib = seekerWithProfile("Md. Rakib Hasan");
        String photo = files.store(FileKind.PHOTO, png(), "me.png").key();
        jdbc.sql("UPDATE seeker_profile SET photo_key = :key WHERE owner_id = :owner")
                .param("key", photo).param("owner", rakib.id()).update();
        String scan = files.store(FileKind.DOCUMENT, pdf(), "licence.pdf").key();
        UUID waiting = document(rakib, "NEEDS_REVIEW", scan);
        UUID verified = document(rakib, "VERIFIED", null);
        audit(admin, "seeker_document:" + verified);
        jdbc.sql("""
                INSERT INTO email_code (email, purpose, code_hash, expires_at)
                VALUES (:email, 'REGISTER', 'hash', now() + interval '10 minutes')""")
                .param("email", rakib.email()).update();

        Account karim = account("EMPLOYER");
        UUID post = job(employer(karim, "Karim Transport", null), "PUBLISHED", null);
        apply(rakib, post).andExpect(status().isCreated());
        save(rakib, post);
        jdbc.sql("""
                INSERT INTO profile_embedding (user_id, model, text_hash, embedding)
                VALUES (:user, 'test', 'hash', CAST(array_fill(CAST(0.1 AS real), ARRAY[1024]) AS halfvec))""")
                .param("user", rakib.id()).update();
        jdbc.sql("INSERT INTO match_preference (user_id, travel_radius_km) VALUES (:user, 5)")
                .param("user", rakib.id()).update();
        notice(rakib, post);
        UUID rakibsChat = chat(karim, rakib, post);

        deleteUser(admin, rakib.id()).andExpect(status().isNoContent());

        assertThat(count("app_user WHERE id = :id", rakib.id())).isZero();
        assertThat(count("seeker_profile WHERE owner_id = :id", rakib.id())).isZero();
        assertThat(count("seeker_document WHERE id IN (:id)", java.util.List.of(waiting, verified))).isZero();
        assertThat(count("job_application WHERE seeker_id = :id", rakib.id())).isZero();
        assertThat(count("saved_job WHERE user_id = :id", rakib.id())).isZero();
        assertThat(count("profile_embedding WHERE user_id = :id", rakib.id())).isZero();
        assertThat(count("match_preference WHERE user_id = :id", rakib.id())).isZero();
        assertThat(count("match_notice WHERE user_id = :id", rakib.id())).isZero();
        assertThat(count("conversation WHERE id = :id", rakibsChat)).isZero();
        assertThat(count("message WHERE conversation_id = :id", rakibsChat)).isZero();
        assertThat(count("notification WHERE user_id = :id", rakib.id())).isZero();
        assertThat(count("email_code WHERE email = :id", rakib.email())).isZero();
        assertThat(count("audit_log WHERE target = :id", "seeker_document:" + verified)).isZero();
        assertThat(files.open(photo)).isEmpty();
        assertThat(files.open(scan)).isEmpty();

        // The employer's post and notifications stay; the job seeker's session ends
        assertThat(count("job WHERE id = :id", post)).isOne();
        assertThat(count("notification WHERE type = 'MESSAGE' AND user_id = :id", karim.id())).isOne();
        mvc.perform(get("/api/v1/seeker/profile").session(rakib.session())).andExpect(status().isUnauthorized());
    }

    @Test
    void adminsListJobSeekersAndEmployersButCannotDeleteAdmins() throws Exception {
        Account admin = account("ADMIN");
        Account rakib = account("SEEKER");
        Account karim = account("EMPLOYER");

        mvc.perform(get(USERS).param("role", "SEEKER").param("q", rakib.email().substring(0, 20)).session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].email").value(rakib.email()))
                .andExpect(jsonPath("$.items[0].role").value("SEEKER"))
                .andExpect(jsonPath("$.items[0].password").value(true))
                .andExpect(jsonPath("$.items[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.items[*].email", not(hasItem(karim.email()))));
        mvc.perform(get(USERS).session(admin.session()))
                .andExpect(jsonPath("$.items[*].email", not(hasItem(admin.email()))));
        mvc.perform(get(USERS + "/counts").session(admin.session()))
                .andExpect(jsonPath("$.SEEKER").isNumber())
                .andExpect(jsonPath("$.EMPLOYER").isNumber())
                .andExpect(jsonPath("$.ADMIN").doesNotExist());

        deleteUser(admin, admin.id())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("admin.user.protected"));
        deleteUser(admin, UUID.randomUUID())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("admin.user.not-found"));
        // Only admins reach these endpoints
        deleteUser(karim, rakib.id()).andExpect(status().isForbidden());
        mvc.perform(get(USERS).session(rakib.session())).andExpect(status().isForbidden());
        assertThat(count("app_user WHERE id = :id", rakib.id())).isOne();
    }

    @Test
    void anAdminMustGiveAReasonToDeleteAnAccount() throws Exception {
        Account admin = account("ADMIN");
        Account rakib = account("SEEKER");

        deleteUser(admin, rakib.id(), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-required"));
        deleteUser(admin, rakib.id(), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-required"));
        deleteUser(admin, rakib.id(), "{\"reason\": \"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-required"));
        deleteUser(admin, rakib.id(), "{\"reason\": \"  spam  \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-too-short"))
                .andExpect(jsonPath("$.detail").value(containsString("10")));
        deleteUser(admin, rakib.id(), "{\"reason\": \"" + "x".repeat(501) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.reason-too-long"));
        assertThat(count("app_user WHERE id = :id", rakib.id())).isOne();
        assertThat(count("audit_log WHERE action = 'USER_DELETED' AND target = :id", "user:" + rakib.id())).isZero();

        // Spaces around the reason are trimmed; a Bangla reason is fine
        deleteUser(admin, rakib.id(), "{\"reason\": \"  ব্যবহারকারী নিজেই অ্যাকাউন্ট মুছতে বলেছেন  \", \"blockSeconds\": 30}")
                .andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT details->>'reason' FROM audit_log WHERE action = 'USER_DELETED' AND target = :t")
                .param("t", "user:" + rakib.id()).query(String.class).single())
                .isEqualTo("ব্যবহারকারী নিজেই অ্যাকাউন্ট মুছতে বলেছেন");
    }

    @Test
    void anAdminMustChooseHowLongTheEmailIsBlockedFrom30SecondsTo1Day() throws Exception {
        Account admin = account("ADMIN");
        Account rakib = account("SEEKER");
        String reason = "{\"reason\": \"" + REASON + "\"";

        deleteUser(admin, rakib.id(), reason + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.block-required"));
        deleteUser(admin, rakib.id(), reason + ", \"blockSeconds\": 29}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.block-range"));
        deleteUser(admin, rakib.id(), reason + ", \"blockSeconds\": 86401}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("admin.user.block-range"));
        assertThat(count("app_user WHERE id = :id", rakib.id())).isOne();

        deleteUser(admin, rakib.id(), reason + ", \"blockSeconds\": 86400}").andExpect(status().isNoContent());
        assertThat(count("app_user WHERE id = :id", rakib.id())).isZero();
    }

    // ------------------------------------------------------------------ helpers

    private Account account(String role) throws Exception {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        UUID id = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role) RETURNING id""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).query(UUID.class).single();
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
        return new Account(id, email, session);
    }

    private Account seekerWithProfile(String name) throws Exception {
        Account seeker = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "%s", "phone": "01712-345678", "homeArea": "Mirpur 10, Dhaka",
                                 "primaryOccupation": "driver", "experienceYears": 6,
                                 "experiences": [{"jobTitle": "Driver", "employerName": "City Bus", "place": "Dhaka",
                                                  "startMonth": "2020-01"}]}"""
                                .formatted(name)))
                .andExpect(status().isOk());
        return seeker;
    }

    private UUID employer(Account owner, String name, String documentKey) {
        return jdbc.sql("""
                        INSERT INTO employer (owner_id, name, kind, address, contact_person, contact_phone, document_key, document_name, document_type,
                                              verification_status, submitted_at)
                        VALUES (:owner, :name, 'SME', 'Tongi', 'Karim', '01712345678', CAST(:key AS text),
                                CASE WHEN CAST(:key AS text) IS NULL THEN NULL ELSE 'licence.pdf' END,
                                CASE WHEN CAST(:key AS text) IS NULL THEN NULL ELSE 'TRADE_LICENCE' END,
                                CASE WHEN CAST(:key AS text) IS NULL THEN 'UNVERIFIED' ELSE 'PENDING' END,
                                CASE WHEN CAST(:key AS text) IS NULL THEN NULL ELSE now() END)
                        RETURNING id""")
                .param("owner", owner.id()).param("name", name).param("key", documentKey)
                .query(UUID.class).single();
    }

    /** A post written straight into the database; PUBLISHED ones are live for 30 days. */
    private UUID job(UUID employerId, String status, UUID repostedFrom) {
        boolean live = !status.equals("DRAFT");
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         hours, wage_min, wage_max, wage_period, latitude, longitude, area_name, status,
                                         published_at, expires_at, reposted_from)
                        VALUES (:employer, 'Driver', 'Driver', 'Work', 'Work', 'driver', '08:00-18:00', 15000, 20000,
                                'MONTHLY', 23.9, 90.4, 'Tongi', :status,
                                CASE WHEN :live THEN now() END, CASE WHEN :live THEN now() + interval '30 days' END,
                                CAST(:from AS uuid))
                        RETURNING id""")
                .param("employer", employerId).param("status", status).param("live", live).param("from", repostedFrom)
                .query(UUID.class).single();
    }

    /** A licence: NEEDS_REVIEW keeps its scan ({@code fileKey}); VERIFIED has none any more. */
    private UUID document(Account seeker, String status, String fileKey) {
        return jdbc.sql("""
                        INSERT INTO seeker_document (user_id, doc_type, codes, file_key, file_name, status, checked_at)
                        VALUES (:user, 'DRIVING_LICENCE', '{driver}', CAST(:key AS text),
                                CASE WHEN CAST(:key AS text) IS NULL THEN NULL ELSE 'licence.pdf' END, :status, now())
                        RETURNING id""")
                .param("user", seeker.id()).param("key", fileKey).param("status", status)
                .query(UUID.class).single();
    }

    /** A post's vector for "Jobs for you" (M3-1). */
    private void jobVector(UUID jobId) {
        jdbc.sql("""
                INSERT INTO job_embedding (job_id, model, text_hash, embedding)
                VALUES (:job, 'test', 'hash', CAST(array_fill(CAST(0.1 AS real), ARRAY[1024]) AS halfvec))""")
                .param("job", jobId).update();
    }

    /** The job seeker was told about a new post (M3-1). */
    private void notice(Account seeker, UUID jobId) {
        jdbc.sql("INSERT INTO match_notice (user_id, job_id, score) VALUES (:user, :job, 0.9)")
                .param("user", seeker.id()).param("job", jobId).update();
    }

    /** The chat about the job seeker's application to the post (M3-4), with a message and a notification each way. */
    private UUID chat(Account employer, Account seeker, UUID jobId) {
        UUID chat = jdbc.sql("""
                        INSERT INTO conversation (application_id, job_id, employer_user_id, seeker_user_id, last_message_at)
                        SELECT id, job_id, :employer, seeker_id, now() FROM job_application
                        WHERE job_id = :job AND seeker_id = :seeker
                        RETURNING id""")
                .param("employer", employer.id()).param("job", jobId).param("seeker", seeker.id())
                .query(UUID.class).single();
        for (Account from : java.util.List.of(employer, seeker)) {
            Account to = from == employer ? seeker : employer;
            jdbc.sql("INSERT INTO message (conversation_id, sender_user_id, body) VALUES (:chat, :from, 'Hello')")
                    .param("chat", chat).param("from", from.id()).update();
            jdbc.sql("""
                    INSERT INTO notification (user_id, type, params, link, group_key)
                    VALUES (:to, 'MESSAGE', '{"count": 1}', '/messages/' || CAST(:chat AS text),
                            'conversation:' || CAST(:chat AS text))""")
                    .param("to", to.id()).param("chat", chat).update();
        }
        return chat;
    }

    /** A moderation case about a post (M3-6); a decided one was dismissed by {@code decidedBy}. */
    private UUID trustCase(UUID jobId, String status, UUID decidedBy) {
        boolean open = status.equals("OPEN");
        return jdbc.sql("""
                        INSERT INTO trust_case (subject_type, subject_id, source, status, decision, note, decided_by,
                                                decided_at)
                        VALUES ('JOB', :job, 'REPORT', :status, CAST(:decision AS text), CAST(:note AS text),
                                CAST(:by AS uuid), CASE WHEN :open THEN NULL ELSE now() END)
                        RETURNING id""")
                .param("job", jobId).param("status", status).param("decision", open ? null : "DISMISS")
                .param("note", open ? null : "Not a scam").param("by", decidedBy).param("open", open)
                .query(UUID.class).single();
    }

    /** A user's report in the case, counted the way the report API counts it. */
    private void report(UUID caseId, Account reporter, UUID jobId) {
        jdbc.sql("""
                INSERT INTO report (case_id, reporter_id, subject_type, subject_id, reason)
                VALUES (:case, :reporter, 'JOB', :job, 'FAKE_JOB')""")
                .param("case", caseId).param("reporter", reporter.id()).param("job", jobId).update();
        jdbc.sql("UPDATE trust_case SET report_count = report_count + 1 WHERE id = :case").param("case", caseId).update();
    }

    private void audit(Account admin, String target) {
        jdbc.sql("""
                INSERT INTO audit_log (actor_id, action, target, details)
                VALUES (:admin, 'TEST_DECISION', :target, '{"name": "kept until the account goes"}')""")
                .param("admin", admin.id()).param("target", target).update();
    }

    private ResultActions apply(Account seeker, UUID jobId) throws Exception {
        return mvc.perform(post("/api/v1/seeker/applications").session(seeker.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                .content("{\"jobId\":\"" + jobId + "\"}"));
    }

    private void save(Account seeker, UUID jobId) throws Exception {
        mvc.perform(put("/api/v1/seeker/saved-jobs/" + jobId).session(seeker.session()).with(csrf()))
                .andExpect(status().is2xxSuccessful());
    }

    static final String REASON = "Posted fake jobs that asked applicants for a fee";

    private ResultActions deleteUser(Account admin, UUID userId) throws Exception {
        return deleteUser(admin, userId, "{\"reason\": \"" + REASON + "\", \"blockSeconds\": 60}");
    }

    /** {@code body} null sends no body at all. */
    private ResultActions deleteUser(Account admin, UUID userId, String body) throws Exception {
        var request = delete(USERS + "/" + userId).session(admin.session()).with(csrf())
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en");
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private long count(String fromWhere, Object id) {
        return jdbc.sql("SELECT count(*) FROM " + fromWhere).param("id", id).query(Long.class).single();
    }

    private static byte[] pdf() {
        return "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60, 60, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }
}
