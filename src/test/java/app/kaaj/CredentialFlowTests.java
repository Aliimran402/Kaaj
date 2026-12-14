package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import app.kaaj.credential.CredentialBadges;
import app.kaaj.credential.CredentialExpired;
import app.kaaj.credential.CredentialExpiring;
import app.kaaj.credential.internal.CredentialReader;
import app.kaaj.credential.internal.ExpiryJob;
import app.kaaj.credential.internal.Samples;
import app.kaaj.credential.internal.StubCredentialReader;
import app.kaaj.shared.DocumentCode;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M1-1 end to end: the real HTTP API (sessions, CSRF, roles), the background check after the commit and the
 * daily job, on a real PostgreSQL started from docker/db/Dockerfile ({@link TestDatabase}), with a stand-in for Gemini
 * ({@link StubCredentialReader}), then a look at the rows and the files. Made-up documents only.
 * Needs Docker Desktop running; without Docker these tests are skipped, not failed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestDatabase.class, CredentialFlowTests.StubReader.class})
@Testcontainers(disabledWithoutDocker = true)
@RecordApplicationEvents
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.admin.email=" + CredentialFlowTests.ADMIN_EMAIL,
        "kaaj.admin.password=" + CredentialFlowTests.ADMIN_PASSWORD,
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class CredentialFlowTests {
    static final String ADMIN_EMAIL = "admin@test.kaaj";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String DOCS = "/api/v1/seeker/documents";
    static final String ADMIN_DOCS = "/api/v1/admin/documents";
    static final Path UPLOADS = Path.of("target/test-uploads/document");

    /** Gemini's stand-in: these tests never call a real AI service. */
    @TestConfiguration(proxyBeanMethods = false)
    static class StubReader {
        @Bean
        @Primary
        CredentialReader stubCredentialReader() {
            return new StubCredentialReader();
        }
    }

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired CredentialBadges badges;
    @Autowired ExpiryJob expiryJob;
    @Autowired ApplicationEvents events;

    // ------------------------------------------------------------------ the whole feature

    @Test
    void rahimsLicenceIsVerifiedWithinSecondsAndTheBadgeShows() throws Exception {
        Account rahim = seekerWithProfile("Md. Rahim Mia");
        String marker = "rahim-" + UUID.randomUUID();
        String number = uniqueLicenceNumber();
        StubCredentialReader.when(marker, Samples.training("MD. RAHIM MIA", number, "Welding", today().plusYears(2).toString(), Samples.SURE));

        String body = upload(rahim, "PRIVATE_TRAINING_CERT", pdf(marker, "licence.pdf"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.type").value("PRIVATE_TRAINING_CERT"))
                .andExpect(jsonPath("$.fileName").value("licence.pdf"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        long started = System.nanoTime();
        awaitStatus(rahim, id, "VERIFIED");
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(15));

        mvc.perform(get(DOCS).session(rahim.session()))
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].codes[0]").value("CERT:welder"))
                .andExpect(jsonPath("$[0].expiresOn").value(today().plusYears(2).toString()))
                .andExpect(jsonPath("$[0].reasons", hasSize(0)))
                .andExpect(jsonPath("$[0].fileUrl").value(nullValue()));
        mvc.perform(get(DOCS + "/badges").session(rahim.session()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].documentId").value(id.toString()))
                .andExpect(jsonPath("$[0].codes[0]").value("CERT:welder"));

        // The photo is deleted; what was read stays
        Map<String, Object> row = jdbc.sql("""
                        SELECT status, file_key, doc_number, reading->>'holderName' AS holder,
                               array_to_string(codes, ',') AS codes, checked_at
                        FROM seeker_document WHERE id = :id""").param("id", id).query().singleRow();
        assertThat(row).containsEntry("status", "VERIFIED")
                .containsEntry("holder", "MD. RAHIM MIA")
                .containsEntry("doc_number", number)
                .containsEntry("codes", "CERT:welder");
        assertThat(row.get("file_key")).isNull();
        assertThat(row.get("checked_at")).isNotNull();
        assertThat(storedFilesWith(marker)).isEmpty();

        // Other modules (the profile page, applicants, matching) read the badge through the public API
        assertThat(badges.of(rahim.id())).singleElement().satisfies(badge -> {
            assertThat(badge.codes()).containsExactly(DocumentCode.certificate("welder"));
            assertThat(DocumentCode.anySatisfies(badge.codes(), DocumentCode.certificate("welder"))).isTrue();
        });

        // The same licence on another account (whose name matches too) needs a look
        Account copy = seekerWithProfile("Md. Rahim Mia");
        String copyMarker = "copy-" + UUID.randomUUID();
        StubCredentialReader.when(copyMarker, Samples.training("MD. RAHIM MIA", number, "Welding", today().plusYears(2).toString(), Samples.SURE));
        UUID copied = idOf(upload(copy, "PRIVATE_TRAINING_CERT", pdf(copyMarker, "licence.pdf")));
        awaitStatus(copy, copied, "NEEDS_REVIEW");
        mvc.perform(get(DOCS).session(copy.session())).andExpect(jsonPath("$[0].reasons[0]").value("DUPLICATE"));
    }

    @Test
    void aNameMismatchWaitsForAnAdminWhoApprovesWithANote() throws Exception {
        Account seeker = seekerWithProfile("Md. Rahim Mia");
        Account admin = signIn(ADMIN_EMAIL, ADMIN_PASSWORD);
        String marker = "karim-" + UUID.randomUUID();
        StubCredentialReader.when(marker, Samples.training("KARIM UDDIN", "DK7654321L00009", "Welding", today().plusYears(1).toString(), Samples.SURE));
        UUID id = idOf(upload(seeker, "PRIVATE_TRAINING_CERT", pdf(marker, "licence.pdf")));
        awaitStatus(seeker, id, "NEEDS_REVIEW");

        // The job seeker sees why, and nothing counts yet
        mvc.perform(get(DOCS).session(seeker.session()))
                .andExpect(jsonPath("$[0].reasons[0]").value("NAME_MISMATCH"))
                .andExpect(jsonPath("$[0].readName").value("KARIM UDDIN"))
                .andExpect(jsonPath("$[0].codes", hasSize(0)))
                .andExpect(jsonPath("$[0].fileUrl").value(DOCS + "/" + id + "/file"));
        mvc.perform(get(DOCS + "/" + id + "/file").session(seeker.session()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"));
        mvc.perform(get(DOCS + "/badges").session(seeker.session())).andExpect(jsonPath("$", hasSize(0)));

        // The admin's quick look: the reading, the profile's name, the photo
        mvc.perform(get(ADMIN_DOCS).param("status", "NEEDS_REVIEW").param("size", "100").session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(id.toString())));
        mvc.perform(get(ADMIN_DOCS + "/" + id).session(admin.session()))
                .andExpect(jsonPath("$.profileName").value("Md. Rahim Mia"))
                .andExpect(jsonPath("$.ownerEmail").value(seeker.email()))
                .andExpect(jsonPath("$.reading.holderName").value("KARIM UDDIN"))
                .andExpect(jsonPath("$.reading.confidence.number").value(0.95))
                .andExpect(jsonPath("$.codes[0]").value("CERT:welder"))
                .andExpect(jsonPath("$.nameScore", lessThan(0.9)))
                .andExpect(jsonPath("$.fileUrl").value(ADMIN_DOCS + "/" + id + "/file"))
                .andExpect(jsonPath("$.fileIsPdf").value(true));
        mvc.perform(get(ADMIN_DOCS + "/" + id + "/file").session(admin.session())).andExpect(status().isOk());
        mvc.perform(get(ADMIN_DOCS + "/counts").session(admin.session()))
                .andExpect(jsonPath("$.NEEDS_REVIEW").isNumber());

        // Approved with a note: verified, logged, photo deleted, decided once
        mvc.perform(decide(admin, id, "{\"decision\":\"VERIFIED\",\"note\":\"Name changed after marriage: checked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.fileUrl").value(nullValue()));
        mvc.perform(get(DOCS + "/badges").session(seeker.session()))
                .andExpect(jsonPath("$[0].codes[0]").value("CERT:welder"));
        mvc.perform(decide(admin, id, "{\"decision\":\"REJECTED\",\"note\":\"late\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("credential.status.invalid-move"));
        assertThat(storedFilesWith(marker)).isEmpty();

        List<Map<String, Object>> audit = jdbc.sql("""
                        SELECT actor_id, action, details->>'codes' AS codes FROM audit_log WHERE target = :target""")
                .param("target", "seeker_document:" + id).query().listOfRows();
        assertThat(audit).singleElement().satisfies(entry -> assertThat(entry)
                .containsEntry("action", "CREDENTIAL_VERIFIED")
                .containsEntry("actor_id", admin.id())
                .containsEntry("codes", "CERT:welder"));
    }

    @Test
    void anUnreadablePhotoCanBeRetakenAndAnAdminRejectsOnlyWithAReason() throws Exception {
        Account seeker = seekerWithProfile("Md. Rahim Mia");
        Account admin = signIn(ADMIN_EMAIL, ADMIN_PASSWORD);

        UUID id = idOf(upload(seeker, "PRIVATE_TRAINING_CERT", pdf("dark-" + UUID.randomUUID(), "dark.pdf")));
        awaitStatus(seeker, id, "NEEDS_REVIEW");
        mvc.perform(get(DOCS).session(seeker.session())).andExpect(jsonPath("$[0].reasons[0]").value("UNREADABLE"));

        String marker = "retake-" + UUID.randomUUID();
        StubCredentialReader.when(marker, Samples.training("MD. RAHIM MIA", uniqueLicenceNumber(), "Welding", today().plusYears(2).toString(), Samples.SURE));
        mvc.perform(retake(seeker, id, pdf(marker, "clear.pdf")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.fileName").value("clear.pdf"));
        awaitStatus(seeker, id, "VERIFIED");
        mvc.perform(retake(seeker, id, pdf(marker, "again.pdf")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("credential.status.invalid-move"));

        UUID certificate = idOf(upload(seeker, "PRIVATE_TRAINING_CERT", pdf("cut-off-" + UUID.randomUUID(), "cert.pdf")));
        awaitStatus(seeker, certificate, "NEEDS_REVIEW");
        mvc.perform(decide(admin, certificate, "{\"decision\":\"REJECTED\"}").header(HttpHeaders.ACCEPT_LANGUAGE, "bn"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("credential.reject.note-required"))
                .andExpect(jsonPath("$.detail").value("নথিটি কেন বাতিল করা হলো লিখুন: চাকরিপ্রার্থী এটি দেখবেন।"));
        mvc.perform(decide(admin, certificate, "{\"decision\":\"VERIFIED\"}"))   // nothing was read: what does it prove?
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("credential.codes.required"));
        mvc.perform(decide(admin, certificate, "{\"decision\":\"VERIFIED\",\"codes\":[\"CERT:astronaut\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("credential.code.invalid"));
        mvc.perform(decide(admin, certificate,
                        "{\"decision\":\"REJECTED\",\"note\":\"The certificate is cut off: upload the whole page\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(get(DOCS).session(seeker.session()))
                .andExpect(jsonPath("$[0].id").value(certificate.toString()))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].note").value("The certificate is cut off: upload the whole page"))
                .andExpect(jsonPath("$[0].fileUrl").value(nullValue()));
    }

    @Test
    void anUploadOrARetakeSentTwiceWithTheSameKeyMakesOneDocument() throws Exception {
        Account seeker = seekerWithProfile("Md. Rahim Mia");
        String key = UUID.randomUUID().toString();
        MockMultipartFile dark = pdf("dark-" + UUID.randomUUID(), "dark.pdf");
        UUID id = idOf(mvc.perform(upload(seeker, "PRIVATE_TRAINING_CERT", dark, key)).andExpect(status().isAccepted()));
        UUID again = idOf(mvc.perform(upload(seeker, "PRIVATE_TRAINING_CERT", dark, key)).andExpect(status().isAccepted()));
        assertThat(again).isEqualTo(id);
        assertThat(jdbc.sql("SELECT count(*) FROM seeker_document WHERE user_id = :user").param("user", seeker.id())
                .query(Integer.class).single()).isOne();
        Account other = seekerWithProfile("Nusrat Jahan");
        mvc.perform(upload(other, "PRIVATE_TRAINING_CERT", dark, key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("credential.idempotency-key-used"));

        awaitStatus(seeker, id, "NEEDS_REVIEW");
        String marker = "retake-" + UUID.randomUUID();
        StubCredentialReader.when(marker, Samples.training("MD. RAHIM MIA", uniqueLicenceNumber(), "Welding", today().plusYears(2).toString(), Samples.SURE));
        String retakeKey = UUID.randomUUID().toString();
        mvc.perform(retake(seeker, id, pdf(marker, "clear.pdf")).header("Idempotency-Key", retakeKey))
                .andExpect(status().isAccepted());
        awaitStatus(seeker, id, "VERIFIED");
        // The same retake again: the document as it is now, not "wrong status"; a new retake is refused
        mvc.perform(retake(seeker, id, pdf(marker, "clear.pdf")).header("Idempotency-Key", retakeKey))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("VERIFIED"));
        mvc.perform(retake(seeker, id, pdf(marker, "clear.pdf")).header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("credential.status.invalid-move"));
    }

    @Test
    void anAdminCanVerifyACertificateGeminiCouldNotRead() throws Exception {
        Account seeker = seekerWithProfile("Md. Rahim Mia");
        Account admin = signIn(ADMIN_EMAIL, ADMIN_PASSWORD);
        UUID id = idOf(upload(seeker, "PRIVATE_VOCATIONAL_CERT", pdf("faded-" + UUID.randomUUID(), "welding.pdf")));
        awaitStatus(seeker, id, "NEEDS_REVIEW");

        mvc.perform(decide(admin, id, "{\"decision\":\"VERIFIED\",\"codes\":[\"CERT:welder\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.codes[0]").value("CERT:welder"))
                .andExpect(jsonPath("$.expiresOn").value(nullValue()));
        assertThat(badges.of(seeker.id())).singleElement()
                .satisfies(badge -> assertThat(badge.codes()).containsExactly(DocumentCode.certificate("welder")));
    }

    @Test
    void anExpiredLicenceIsRefusedAndTheDailyJobRemindsThenExpires() throws Exception {
        Account seeker = seekerWithProfile("Md. Rahim Mia");
        String expiredMarker = "expired-" + UUID.randomUUID();
        StubCredentialReader.when(expiredMarker, Samples.training("MD. RAHIM MIA", "DK1112223L00004", "Welding",
                today().minusDays(1).toString(), Samples.SURE));
        UUID refused = idOf(upload(seeker, "PRIVATE_TRAINING_CERT", pdf(expiredMarker, "old.pdf")));
        awaitStatus(seeker, refused, "EXPIRED");
        mvc.perform(get(DOCS).session(seeker.session()))
                .andExpect(jsonPath("$[0].reasons[0]").value("EXPIRED"))
                .andExpect(jsonPath("$[0].fileUrl").value(nullValue()));
        assertThat(storedFilesWith(expiredMarker)).isEmpty();

        String marker = "valid-" + UUID.randomUUID();
        StubCredentialReader.when(marker, Samples.training("MD. RAHIM MIA", "DK3334445L00006", "Welding", today().plusYears(1).toString(), Samples.SURE));
        UUID valid = idOf(upload(seeker, "PRIVATE_TRAINING_CERT", pdf(marker, "new.pdf")));
        awaitStatus(seeker, valid, "VERIFIED");

        // 20 days left: one reminder, however often the job runs
        setExpiry(valid, today().plusDays(20));
        events.clear();
        expiryJob.run(today());
        expiryJob.run(today());
        assertThat(reminders(valid)).hasSize(1);
        mvc.perform(get(DOCS).session(seeker.session()))
                .andExpect(jsonPath("$[0].id").value(valid.toString()))
                .andExpect(jsonPath("$[0].expiringSoon").value(true));

        // Its last valid day was yesterday: no badge, even before the job runs; then the job expires it
        setExpiry(valid, today().minusDays(1));
        mvc.perform(get(DOCS + "/badges").session(seeker.session())).andExpect(jsonPath("$", hasSize(0)));
        expiryJob.run(today());
        assertThat(events.stream(CredentialExpired.class).filter(e -> e.documentId().equals(valid))).hasSize(1);
        assertThat(statusOf(valid)).isEqualTo("EXPIRED");
    }

    // ------------------------------------------------------------------ rules

    @Test
    void rolesOwnershipFilesAndTheDailyUploadLimit() throws Exception {
        mvc.perform(get(DOCS)).andExpect(status().isUnauthorized());
        Account employer = account("EMPLOYER");
        mvc.perform(get(DOCS).session(employer.session())).andExpect(status().isForbidden());
        mvc.perform(get(ADMIN_DOCS).session(employer.session())).andExpect(status().isForbidden());

        Account noProfile = account("SEEKER");
        upload(noProfile, "PRIVATE_TRAINING_CERT", pdf("x", "a.pdf"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("credential.profile-missing"));
        mvc.perform(get(ADMIN_DOCS).session(noProfile.session())).andExpect(status().isForbidden());

        Account owner = seekerWithProfile("Md. Rahim Mia");
        Account other = seekerWithProfile("Nusrat Jahan");
        upload(owner, "PRIVATE_TRAINING_CERT", new MockMultipartFile("file", "licence.png", "image/png",
                "just some text".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("file.wrong-type"));
        byte[] big = new byte[3 * 1024 * 1024 + 10];
        System.arraycopy("%PDF-1.7".getBytes(StandardCharsets.US_ASCII), 0, big, 0, 8);
        upload(owner, "PRIVATE_TRAINING_CERT", new MockMultipartFile("file", "big.pdf", "application/pdf", big))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("file.too-large"));
        mvc.perform(multipart(DOCS).file(pdf("no-token", "a.pdf")).param("type", "PRIVATE_TRAINING_CERT")
                .session(owner.session())).andExpect(status().isForbidden());   // no CSRF token

        // Someone else's document is "not found"
        UUID id = idOf(upload(owner, "PRIVATE_TRAINING_CERT", pdf("blurred-" + UUID.randomUUID(), "a.pdf")));
        awaitStatus(owner, id, "NEEDS_REVIEW");
        mvc.perform(get(DOCS + "/" + id + "/file").session(other.session())).andExpect(status().isNotFound());
        mvc.perform(delete(DOCS + "/" + id).session(other.session()).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(retake(other, id, pdf("z", "b.pdf"))).andExpect(status().isNotFound());
        mvc.perform(get(DOCS).session(other.session())).andExpect(jsonPath("$", hasSize(0)));

        // The owner removes it: the row and the photo are gone
        mvc.perform(delete(DOCS + "/" + id).session(owner.session()).with(csrf())).andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT count(*) FROM seeker_document WHERE id = :id").param("id", id)
                .query(Integer.class).single()).isZero();

        // 10 uploads a day: the refused files above didn't count, the one removed did
        for (int i = 0; i < 9; i++) {
            upload(owner, "PRIVATE_TRAINING_CERT", pdf("limit-" + i + "-" + UUID.randomUUID(), "c.pdf"))
                    .andExpect(status().isAccepted());
        }
        upload(owner, "PRIVATE_TRAINING_CERT", pdf("one-too-many", "c.pdf"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("credential.upload.too-many"));
    }

    @Test
    void theDatabaseItselfRefusesBrokenRows() {
        assertThat(jdbc.sql("SELECT success FROM flyway_schema_history WHERE version = '110'")
                .query(Boolean.class).single()).isTrue();
        UUID owner = createUser("SEEKER").id();
        String insert = "INSERT INTO seeker_document (user_id, doc_type, status, file_key, codes, note, checked_at) "
                + "VALUES (:owner, %s)";

        // verified without saying what it proves
        assertRefused(insert.formatted("'PRIVATE_TRAINING_CERT', 'VERIFIED', NULL, '{}', NULL, now()"), owner);
        // verified, but the photo kept
        assertRefused(insert.formatted("'PRIVATE_TRAINING_CERT', 'VERIFIED', 'document-x.jpg', '{CERT:welder}', NULL, now()"), owner);
        // rejected without a reason
        assertRefused(insert.formatted("'PRIVATE_TRAINING_CERT', 'REJECTED', NULL, '{}', NULL, now()"), owner);
        // waiting for the check without a photo
        assertRefused(insert.formatted("'PRIVATE_TRAINING_CERT', 'PENDING', NULL, '{}', NULL, NULL"), owner);
        // a national ID: not a job seeker's document in Kaaj
        assertRefused(insert.formatted("'NATIONAL_ID', 'PENDING', 'document-y.jpg', '{}', NULL, NULL"), owner);

        assertThat(jdbc.sql(insert.formatted("'PRIVATE_TRAINING_CERT', 'PENDING', 'document-z.pdf', '{}', NULL, NULL"))
                .param("owner", owner).update()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ helpers

    private void assertRefused(String sql, UUID owner) {
        assertThatThrownBy(() -> jdbc.sql(sql).param("owner", owner).update())
                .as(sql).isInstanceOf(DataIntegrityViolationException.class);
    }

    /** A job seeker with a profile: the name on documents is checked against it. */
    @Test
    void oldDocumentTypesAreUnavailableForUploadReviewAndBadges() throws Exception {
        Account owner = seekerWithProfile("Rahim Mia");
        Account admin = signIn(ADMIN_EMAIL, ADMIN_PASSWORD);
        for (String type : List.of("DRIVING_LICENCE", "VOCATIONAL_CERT", "TRAINING_CERT")) {
            upload(owner, type, pdf("unsupported", "unsupported.pdf")).andExpect(status().isBadRequest());
            UUID old = jdbc.sql("""
                    INSERT INTO seeker_document (user_id, doc_type, status, checked_at, codes)
                    VALUES (:owner, :type, 'VERIFIED', now(), '{DRIVING_PRO_LIGHT}') RETURNING id
                    """).param("owner", owner.id()).param("type", type).query(UUID.class).single();
            mvc.perform(get(ADMIN_DOCS + "/" + old).session(admin.session())).andExpect(status().isNotFound());
            mvc.perform(get(DOCS + "/" + old + "/file").session(owner.session())).andExpect(status().isNotFound());
        }
        mvc.perform(get(DOCS).session(owner.session())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(DOCS + "/badges").session(owner.session())).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void aMisclassifiedUploadCannotBecomeABadge() throws Exception {
        Account owner = seekerWithProfile("Rahim Mia");
        String marker = "wrong-issuer-" + UUID.randomUUID();
        StubCredentialReader.when(marker, new app.kaaj.credential.internal.CredentialReading(
                app.kaaj.credential.internal.CredentialReading.Kind.OTHER, "", "", "", "", "", "",
                Samples.SURE, List.of()));
        UUID id = idOf(upload(owner, "PRIVATE_TRAINING_CERT", pdf(marker, "sample.pdf")));
        awaitStatus(owner, id, "REJECTED");
        assertThat(storedFilesWith(marker)).isEmpty();
        mvc.perform(get(DOCS + "/badges").session(owner.session())).andExpect(jsonPath("$").isEmpty());
        assertThat(jdbc.sql("select reading is null and doc_number is null from seeker_document where id = :id")
                .param("id", id).query(Boolean.class).single()).isTrue();
    }

    private Account seekerWithProfile(String name) throws Exception {
        Account seeker = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "%s", "phone": "01712345678", "homeArea": "Tongi, Gazipur",
                                 "primaryOccupation": "driver"}""".formatted(name)))
                .andExpect(status().isOk());
        return seeker;
    }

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

    private ResultActions upload(Account account, String type, MockMultipartFile file) throws Exception {
        return mvc.perform(multipart(DOCS).file(file).param("type", type).session(account.session()).with(csrf()));
    }

    private MockMultipartHttpServletRequestBuilder upload(Account account, String type, MockMultipartFile file, String key) {
        MockMultipartHttpServletRequestBuilder request = multipart(DOCS).file(file);
        request.param("type", type).header("Idempotency-Key", key).session(account.session()).with(csrf());
        return request;
    }

    private MockMultipartHttpServletRequestBuilder retake(Account account, UUID id, MockMultipartFile file) {
        MockMultipartHttpServletRequestBuilder request = multipart(DOCS + "/" + id + "/retake").file(file);
        request.session(account.session()).with(csrf());
        return request;
    }

    private MockHttpServletRequestBuilder decide(Account admin, UUID id, String json) {
        return post(ADMIN_DOCS + "/" + id + "/decision").session(admin.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    /** The background check runs after the commit: wait for it (it is instant with the stand-in). */
    private void awaitStatus(Account account, UUID id, String expected) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        String last = null;
        while (System.nanoTime() < deadline) {
            String body = mvc.perform(get(DOCS).session(account.session())).andReturn().getResponse().getContentAsString();
            List<String> statuses = JsonPath.read(body, "$[?(@.id == '" + id + "')].status");
            last = statuses.isEmpty() ? null : statuses.getFirst();
            if (expected.equals(last)) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Document " + id + " is " + last + ", not " + expected);
    }

    private String statusOf(UUID id) {
        return jdbc.sql("SELECT status FROM seeker_document WHERE id = :id").param("id", id).query(String.class).single();
    }

    private void setExpiry(UUID id, LocalDate date) {
        jdbc.sql("UPDATE seeker_document SET expires_on = :date WHERE id = :id").param("date", date).param("id", id).update();
    }

    private Stream<CredentialExpiring> reminders(UUID id) {
        return events.stream(CredentialExpiring.class).filter(e -> e.documentId().equals(id));
    }

    /** Stored files that still hold the marker: none once a result is final. */
    private static List<Path> storedFilesWith(String marker) throws IOException {
        if (!Files.isDirectory(UPLOADS)) return List.of();
        try (Stream<Path> files = Files.list(UPLOADS)) {
            return files.filter(file -> {
                try {
                    return new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1).contains(marker);
                } catch (IOException e) {
                    return false;   // deleted while we looked
                }
            }).toList();
        }
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private static MockMultipartFile pdf(String marker, String name) {
        return new MockMultipartFile("file", name, "application/pdf", StubCredentialReader.pdf(marker));
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Dhaka"));
    }

    /** A licence number no other test uses: one licence verified on two accounts needs a look (DUPLICATE). */
    private static String uniqueLicenceNumber() {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        return "DK%07dL%05d".formatted(random.nextInt(10_000_000), random.nextInt(100_000));
    }
}
