package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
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
 * Feature M1-2 end to end: the real HTTP API (sessions, CSRF, roles) on a real PostgreSQL started from
 * docker/db/Dockerfile (see {@link TestDatabase}), then a look at the rows in the database.
 * Needs Docker Desktop running; without Docker these tests are skipped, not failed.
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
class SeekerProfileFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String PROFILE = "/api/v1/seeker/profile";
    static final Path PHOTOS = Path.of("target/test-uploads/photo");

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired SeekerDirectory seekers;

    // ------------------------------------------------------------------ the whole feature

    @Test
    void aSeekerBuildsTheirProfileAndTheMeterFollows() throws Exception {
        Account rakib = account("SEEKER");

        mvc.perform(get(PROFILE).session(rakib.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("seeker.profile.missing"));

        // 1. Everything but the photo: 90 %, and the meter asks for the photo
        mvc.perform(save(rakib, FULL_PROFILE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Md. Rakib Hasan"))
                .andExpect(jsonPath("$.phone").value("01712345678"))
                .andExpect(jsonPath("$.primaryOccupation").value("driver"))
                .andExpect(jsonPath("$.otherOccupations", contains("pickup-driver")))
                .andExpect(jsonPath("$.skills", hasSize(3)))
                .andExpect(jsonPath("$.languages", contains("BANGLA", "ENGLISH_BASIC")))
                .andExpect(jsonPath("$.shifts", contains("DAY")))
                .andExpect(jsonPath("$.wagePeriod").value("MONTHLY"))
                .andExpect(jsonPath("$.experiences[0].jobTitle").value("Driver"))
                .andExpect(jsonPath("$.experiences[0].startMonth").value("2020-01"))
                .andExpect(jsonPath("$.experiences[0].current").value(true))
                .andExpect(jsonPath("$.completeness").value(90))
                .andExpect(jsonPath("$.missing[0].field").value("photo"))
                .andExpect(jsonPath("$.missing[0].points").value(10))
                .andExpect(jsonPath("$.photoUrl").value(nullValue()));

        // 2. The photo: 100 %, and only its owner can open it
        String photoUrl = JsonPath.read(uploadPhoto(rakib, png("me.png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completeness").value(100))
                .andExpect(jsonPath("$.missing", hasSize(0)))
                .andExpect(jsonPath("$.photoUrl", startsWith(PROFILE + "/photo?v=")))
                .andReturn().getResponse().getContentAsString(), "$.photoUrl");
        mvc.perform(get(photoUrl).session(rakib.session()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("private")));

        // 3. The rows in the database
        UUID profileId = jdbc.sql("SELECT id FROM seeker_profile WHERE owner_id = :owner").param("owner", rakib.id())
                .query(UUID.class).single();
        Map<String, Object> row = jdbc.sql("""
                        SELECT phone, home_area, primary_occupation, array_to_string(skills, '|') AS skills,
                               array_to_string(shifts, ',') AS shifts, expected_wage_min, wage_period, photo_key
                        FROM seeker_profile WHERE id = :id""").param("id", profileId).query().singleRow();
        assertThat(row).containsEntry("phone", "01712345678")
                .containsEntry("home_area", "Mirpur 10, Dhaka")
                .containsEntry("primary_occupation", "driver")
                .containsEntry("skills", "Heavy vehicle driving|Route knowledge – Dhaka|Vehicle maintenance")
                .containsEntry("shifts", "DAY")
                .containsEntry("expected_wage_min", 22000)
                .containsEntry("wage_period", "MONTHLY");
        assertThat(PHOTOS.resolve((String) row.get("photo_key"))).exists();
        Map<String, Object> job = jdbc.sql("SELECT sort_order, job_title, start_month::text AS start, end_month FROM seeker_experience WHERE profile_id = :id")
                .param("id", profileId).query().singleRow();
        assertThat(job).containsEntry("job_title", "Driver").containsEntry("start", "2020-01-01");
        assertThat(job.get("end_month")).isNull();

        // 4. Saving a smaller form clears what was emptied (and the work history)
        mvc.perform(save(rakib, """
                        {"fullName": "Md. Rakib Hasan", "phone": "01712345678", "homeArea": "Mirpur 10, Dhaka",
                         "primaryOccupation": "driver"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills", hasSize(0)))
                .andExpect(jsonPath("$.experiences", hasSize(0)))
                .andExpect(jsonPath("$.openToWork").value(true))
                .andExpect(jsonPath("$.completeness").value(46));   // 36 + photo
        assertThat(jdbc.sql("SELECT count(*) FROM seeker_experience WHERE profile_id = :id").param("id", profileId)
                .query(Integer.class).single()).isZero();

        // 5. Other modules read the profile without the phone number
        SeekerSummary summary = seekers.findByOwner(rakib.id()).orElseThrow();
        assertThat(summary.fullName()).isEqualTo("Md. Rakib Hasan");
        assertThat(summary.hasPhoto()).isTrue();
        assertThat(SeekerSummary.class.getRecordComponents()).extracting(java.lang.reflect.RecordComponent::getName).doesNotContain("phone");
        assertThat(seekers.findAllByOwner(List.of(rakib.id(), UUID.randomUUID()))).containsOnlyKeys(rakib.id());
    }

    @Test
    void aNewPhotoReplacesTheOldFileAndCanBeRemoved() throws Exception {
        Account seeker = account("SEEKER");
        uploadPhoto(seeker, png("me.png"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("seeker.profile.missing"));

        mvc.perform(save(seeker, FULL_PROFILE)).andExpect(status().isOk());
        uploadPhoto(seeker, png("first.png")).andExpect(status().isOk());
        String first = photoKey(seeker);
        uploadPhoto(seeker, png("second.png")).andExpect(status().isOk());
        String second = photoKey(seeker);
        assertThat(second).isNotEqualTo(first);
        assertThat(PHOTOS.resolve(first)).doesNotExist();
        assertThat(PHOTOS.resolve(second)).exists();

        MockMultipartFile pdf = new MockMultipartFile("file", "me.pdf", "application/pdf",
                "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.US_ASCII));
        uploadPhoto(seeker, pdf)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("file.wrong-type.photo"));

        mvc.perform(delete(PROFILE + "/photo").session(seeker.session()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrl").value(nullValue()))
                .andExpect(jsonPath("$.missing[0].field").value("photo"));
        assertThat(PHOTOS.resolve(second)).doesNotExist();
        mvc.perform(get(PROFILE + "/photo").session(seeker.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("seeker.photo.missing"));
    }

    // ------------------------------------------------------------------ rules

    @Test
    void onlyTheSeekerReachesTheirProfileAndBadInputIsExplained() throws Exception {
        Account seeker = account("SEEKER");
        Account employer = account("EMPLOYER");

        mvc.perform(get(PROFILE)).andExpect(status().isUnauthorized());
        mvc.perform(get(PROFILE).session(employer.session())).andExpect(status().isForbidden());
        mvc.perform(put(PROFILE).session(seeker.session())   // no CSRF token
                        .contentType(MediaType.APPLICATION_JSON).content(FULL_PROFILE))
                .andExpect(status().isForbidden());

        mvc.perform(save(seeker, """
                        {"fullName": "R", "phone": "12345", "homeArea": "", "primaryOccupation": "",
                         "experienceYears": 99, "expectedWageMin": -5}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.validation"))
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.phone").exists())
                .andExpect(jsonPath("$.errors.homeArea").exists())
                .andExpect(jsonPath("$.errors.primaryOccupation").exists())
                .andExpect(jsonPath("$.errors.experienceYears").exists())
                .andExpect(jsonPath("$.errors.expectedWageMin").exists());

        mvc.perform(save(seeker, FULL_PROFILE.replace("\"pickup-driver\"", "\"astronaut\""))
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "bn"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("seeker.occupation.unknown"))
                .andExpect(jsonPath("$.detail").value("\"astronaut\" পেশাটি আমাদের তালিকায় নেই। তালিকা থেকে একটি বেছে নিন।"));
        mvc.perform(save(seeker, FULL_PROFILE.replace("\"expectedWageMin\": 22000", "\"expectedWageMin\": 30000")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("seeker.wage.range"));
        mvc.perform(save(seeker, FULL_PROFILE.replace("2020-01", "2099-01")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("seeker.experience.future"));

        mvc.perform(get(PROFILE).session(seeker.session())).andExpect(status().isNotFound());   // nothing was saved
    }

    @Test
    void theOccupationListIsPublic() throws Exception {
        mvc.perform(get("/api/v1/taxonomy/occupations").param("q", "raj mistri"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("mason")))
                .andExpect(jsonPath("$[0].bn").value("রাজমিস্ত্রি"));
        mvc.perform(get("/api/v1/taxonomy/skills").param("occupation", "welder"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("arc-welding", "gas-welding")));
    }

    @Test
    void theDatabaseItselfRefusesBrokenRows() {
        assertThat(jdbc.sql("SELECT success FROM flyway_schema_history WHERE version = '120'")
                .query(Boolean.class).single()).isTrue();
        UUID owner = createUser("SEEKER").id();

        String insert = """
                INSERT INTO seeker_profile (owner_id, full_name, phone, home_area, primary_occupation%s)
                VALUES (:owner, 'Rakib', '01712345678', 'Mirpur', 'driver'%s)""";
        // a phone number that was not cleaned
        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO seeker_profile (owner_id, full_name, phone, home_area, primary_occupation)
                        VALUES (:owner, 'Rakib', '+880 1712-345678', 'Mirpur', 'driver')""")
                .param("owner", owner).update()).isInstanceOf(DataIntegrityViolationException.class);
        // a shift that doesn't exist
        assertThatThrownBy(() -> jdbc.sql(insert.formatted(", shifts", ", ARRAY['EVENING']")).param("owner", owner).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        // a wage range upside down
        assertThatThrownBy(() -> jdbc.sql(insert.formatted(", expected_wage_min, expected_wage_max, wage_period",
                        ", 30000, 20000, 'MONTHLY'")).param("owner", owner).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        // a wage without a period
        assertThatThrownBy(() -> jdbc.sql(insert.formatted(", expected_wage_min", ", 20000")).param("owner", owner).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        // one profile per account
        jdbc.sql(insert.formatted("", "")).param("owner", owner).update();
        assertThatThrownBy(() -> jdbc.sql(insert.formatted("", "")).param("owner", owner).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        // a job that ends before it starts
        UUID profileId = jdbc.sql("SELECT id FROM seeker_profile WHERE owner_id = :owner").param("owner", owner)
                .query(UUID.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO seeker_experience (profile_id, sort_order, job_title, start_month, end_month)
                        VALUES (:id, 0, 'Driver', '2022-05-01', '2021-01-01')""")
                .param("id", profileId).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    // ------------------------------------------------------------------ helpers

    static final String FULL_PROFILE = """
            {"fullName": " Md. Rakib Hasan ", "phone": "+880 1712-345678", "homeArea": "Mirpur 10, Dhaka",
             "homeLatitude": 23.8069, "homeLongitude": 90.3687, "languages": ["ENGLISH_BASIC", "BANGLA"],
             "primaryOccupation": "driver", "otherOccupations": ["pickup-driver"],
             "skills": ["Heavy vehicle driving", "Route knowledge – Dhaka", "Vehicle maintenance"],
             "experienceYears": 6, "educationLevel": "SSC", "institution": "Mirpur Model School",
             "preferredArea": "Dhaka city", "expectedWageMin": 22000, "expectedWageMax": 28000,
             "wagePeriod": "MONTHLY", "jobType": "FULL_TIME", "shifts": ["DAY"], "openToWork": true,
             "experiences": [{"jobTitle": "Driver", "employerName": "Bismillah Transport", "place": "Dhaka",
                              "startMonth": "2020-01", "description": "Safe passenger and goods transport"}]}""";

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
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(created.email(), PASSWORD)))
                .andExpect(status().isOk());
        return new Account(created.id(), created.email(), session);
    }

    private MockHttpServletRequestBuilder save(Account account, String json) {
        return put(PROFILE).session(account.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private ResultActions uploadPhoto(Account account, MockMultipartFile file) throws Exception {
        return mvc.perform(multipart(PROFILE + "/photo").file(file).session(account.session()).with(csrf()));
    }

    private String photoKey(Account account) {
        return jdbc.sql("SELECT photo_key FROM seeker_profile WHERE owner_id = :owner").param("owner", account.id())
                .query(String.class).single();
    }

    private static MockMultipartFile png(String name) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60, 60, BufferedImage.TYPE_INT_RGB), "png", out);
        return new MockMultipartFile("file", name, "image/png", out.toByteArray());
    }
}
