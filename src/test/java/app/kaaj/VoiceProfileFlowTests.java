package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import app.kaaj.seeker.internal.StubVoiceReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M3-3 end to end: the real HTTP API with the real Taxonomy, on a real PostgreSQL (see {@link TestDatabase}).
 * Gemini is replaced by {@link StubVoiceReader}, so nothing is sent anywhere. Needs Docker Desktop; skipped without it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestDatabase.class, VoiceProfileFlowTests.StubReader.class})
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "kaaj.voice.per-day=4",
        "spring.docker.compose.enabled=false"
})
class VoiceProfileFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String VOICE = "/api/v1/seeker/voice-profile";

    @TestConfiguration(proxyBeanMethods = false)
    static class StubReader {
        @Bean
        @Primary
        StubVoiceReader stubVoiceReader() {
            return new StubVoiceReader();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @AfterEach
    void aiOff() {
        StubVoiceReader.off();
    }

    @Test
    void withoutAiTheBrowsersWordsAreReadByTheRulesAndNothingIsSaved() throws Exception {
        MockHttpSession rakib = account("SEEKER");
        mvc.perform(get(VOICE + "/settings").session(rakib))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiEnabled").value(false))
                .andExpect(jsonPath("$.maxSeconds").value(90));

        read(rakib, null, "Amar nam Rakib Hasan. Ami 6 bochor dhore driver, pickup o chalai. Mirpur 10 e thaki, Dhaka "
                + "shohore kaj korte chai. Beton 18 theke 22 hajar. Diner shift. SSC pass.", "bn")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("RULES"))
                .andExpect(jsonPath("$.fields.fullName").value("Rakib Hasan"))
                .andExpect(jsonPath("$.fields.primaryOccupation").value("pickup-driver"))
                .andExpect(jsonPath("$.fields.experienceYears").value(6))
                .andExpect(jsonPath("$.fields.homeArea").value("Mirpur 10"))
                .andExpect(jsonPath("$.fields.preferredArea").value("Dhaka"))
                .andExpect(jsonPath("$.fields.expectedWageMin").value(18000))
                .andExpect(jsonPath("$.fields.expectedWageMax").value(22000))
                .andExpect(jsonPath("$.fields.shifts", contains("DAY")))
                .andExpect(jsonPath("$.fields.educationLevel").value("SSC"))
                .andExpect(jsonPath("$.notHeard", contains("skills")));

        // Bangla, with the real (spelling-tolerant) taxonomy: everyday words are not taken for occupations
        read(rakib, null, "আমার নাম সুমি আক্তার। আমি চার বছর ধরে বাবুর্চির কাজ করি, ঘর পরিষ্কারও করতে পারি। আমি সাভারে থাকি। "
                + "দৈনিক ৭০০ টাকা চাই। রাতের শিফটে কাজ করতে পারি।", "bn")
                .andExpect(jsonPath("$.fields.fullName").value("সুমি আক্তার"))
                .andExpect(jsonPath("$.fields.primaryOccupation").value("cook"))
                .andExpect(jsonPath("$.fields.otherOccupations").isEmpty())
                .andExpect(jsonPath("$.fields.skills", contains("ঘর পরিষ্কার")))
                .andExpect(jsonPath("$.fields.experienceYears").value(4))
                .andExpect(jsonPath("$.fields.homeArea").value("সাভার"))
                .andExpect(jsonPath("$.fields.expectedWageMin").value(700))
                .andExpect(jsonPath("$.fields.wagePeriod").value("DAILY"))
                .andExpect(jsonPath("$.fields.shifts", contains("NIGHT")));

        // The profile wasn't touched: the job seeker saves the reviewed values with the form
        mvc.perform(get("/api/v1/seeker/profile").session(rakib)).andExpect(status().isNotFound());
        assertThat(jdbc.sql("SELECT count(*) FROM seeker_profile").query(Integer.class).single()).isZero();
    }

    @Test
    void withAiTheRecordingIsReadAndTheRulesFillWhatTheAiLeftOut() throws Exception {
        MockHttpSession seeker = account("SEEKER");
        StubVoiceReader.hears("Ami electrician, Uttara te thaki, 5 bochor kaj korchi, beton 25 hajar",
                "Karim Uddin", List.of("electrician"), 5, 25000, 25000);
        byte[] recording = wav(20);

        read(seeker, recording, "", "bn")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("AI"))
                .andExpect(jsonPath("$.transcript").value("Ami electrician, Uttara te thaki, 5 bochor kaj korchi, beton 25 hajar"))
                .andExpect(jsonPath("$.fields.fullName").value("Karim Uddin"))
                .andExpect(jsonPath("$.fields.primaryOccupation").value("electrician"))
                .andExpect(jsonPath("$.fields.homeArea").value("Uttara"))   // the AI left it out; the rules found it
                .andExpect(jsonPath("$.fields.expectedWageMin").value(25000))
                .andExpect(jsonPath("$.heard", hasItem("homeArea")));
        assertThat(StubVoiceReader.lastAudio()).isEqualTo(recording);

        // The AI fails (quota, timeout): the browser's words are read by the rules instead
        StubVoiceReader.hears(null, null, null, null, null, null);
        read(seeker, recording, "ami plumber, 3 bochor", "bn")
                .andExpect(jsonPath("$.source").value("RULES"))
                .andExpect(jsonPath("$.fields.primaryOccupation").value("plumber"));
        read(seeker, recording, "", "bn")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("voice.transcript-needed"));
    }

    @Test
    void badInputIsExplainedAndOnlyJobSeekersMayUseIt() throws Exception {
        MockHttpSession seeker = account("SEEKER");
        read(seeker, null, "  ", "bn").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("voice.nothing"));
        // Only a recording, and no AI to listen to it
        read(seeker, wav(10), null, "bn").andExpect(jsonPath("$.code").value("voice.transcript-needed"));
        read(seeker, "not a wav file at all, just some text bytes".getBytes(StandardCharsets.US_ASCII), "x", "bn")
                .andExpect(jsonPath("$.code").value("voice.audio.wrong-type"));
        read(seeker, null, "x".repeat(3001), "bn").andExpect(jsonPath("$.code").value("voice.transcript.too-long"));

        mvc.perform(get(VOICE + "/settings")).andExpect(status().isUnauthorized());
        mvc.perform(get(VOICE + "/settings").session(account("EMPLOYER"))).andExpect(status().isForbidden());
        mvc.perform(multipart(VOICE).param("transcript", "ami driver").session(seeker))   // no CSRF token
                .andExpect(status().isForbidden());
    }

    @Test
    void fourVoiceNotesADayInThisTest() throws Exception {
        MockHttpSession seeker = account("SEEKER");
        for (int i = 0; i < 4; i++) read(seeker, null, "ami driver", "bn").andExpect(status().isOk());
        read(seeker, null, "ami driver", "en")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("voice.limit"))
                .andExpect(jsonPath("$.fields").doesNotExist());
        read(account("SEEKER"), null, "ami driver", "bn")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fields.languages", not(hasItem("ENGLISH_BASIC"))));
    }

    // ---- helpers

    @Test
    void guidedAnswersUseTheQuestionAndKeepCorrectionsSeparateFromSavedDetails() throws Exception {
        MockHttpSession worker = account("SEEKER");
        answer(worker, "fullName", "আমার নাম রহিম। আমি পাঁচ বছর ধরে গাড়ি চালাই।")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fields.fullName").value("রহিম"))
                .andExpect(jsonPath("$.fields.primaryOccupation").value("driver"))
                .andExpect(jsonPath("$.fields.experienceYears").value(5));
        answer(worker, "preferredArea", "মিরপুরে। মাসে ২০ থেকে ২৫ হাজার টাকা চাই।")
                .andExpect(jsonPath("$.fields.preferredArea").value("মিরপুর"))
                .andExpect(jsonPath("$.fields.homeArea").doesNotExist())
                .andExpect(jsonPath("$.fields.expectedWageMin").value(20000))
                .andExpect(jsonPath("$.fields.expectedWageMax").value(25000))
                .andExpect(jsonPath("$.fields.wagePeriod").value("MONTHLY"));
        answer(worker, "shifts", "দিনের শিফটে। আর অভিজ্ঞতা পাঁচ বছর নয়, ছয় বছর।")
                .andExpect(jsonPath("$.fields.experienceYears").value(6))
                .andExpect(jsonPath("$.fields.shifts", contains("DAY")));
        answer(worker, "experienceYears", "৭").andExpect(jsonPath("$.fields.experienceYears").value(7));
        answer(worker, "unrecognised", "বাবুর্চি").andExpect(status().isBadRequest());
    }

    @Test
    void missingExperienceDoesNotBecomeZeroOrOverwriteAnEarlierAnswer() throws Exception {
        MockHttpSession worker = account("SEEKER");
        StubVoiceReader.hears("Driver", null, List.of("driver"), 0, null, null);
        answer(worker, "primaryOccupation", "Driver")
                .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("AI"))
                .andExpect(jsonPath("$.fields.experienceYears").doesNotExist())
                .andExpect(jsonPath("$.heard", not(hasItem("experienceYears"))))
                .andExpect(jsonPath("$.notHeard", hasItem("experienceYears")));
        answer(worker, "preferredArea", "Mirpur")
                .andExpect(jsonPath("$.heard", not(hasItem("experienceYears"))));
        answer(worker, "experienceYears", "No experience")
                .andExpect(jsonPath("$.fields.experienceYears").value(0))
                .andExpect(jsonPath("$.heard", hasItem("experienceYears")));
        read(worker, null, "I am a driver", "en")
                .andExpect(jsonPath("$.fields.experienceYears").doesNotExist());
    }

    @Test
    void guidedCorrectionsSurviveModelDisagreementAndTheInterviewContinuesAfterTheModelLimit() throws Exception {
        MockHttpSession worker = account("SEEKER");
        byte[] recording = wav(2);
        StubVoiceReader.hears("Mirpur", null, List.of(), null, null, null);
        mvc.perform(multipart(VOICE).file(new MockMultipartFile("audio", "voice.wav", "audio/wav", recording))
                        .param("question", "preferredArea").param("language", "en").session(worker).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fields.preferredArea").value("Mirpur"))
                .andExpect(jsonPath("$.fields.homeArea").doesNotExist());
        assertThat(StubVoiceReader.lastAudio()).isEqualTo(recording);
        StubVoiceReader.hears("five years", null, List.of(), 5, null, null);
        answer(worker, "experienceYears", "six")
                .andExpect(jsonPath("$.fields.experienceYears").value(6))
                .andExpect(jsonPath("$.transcript").value("six"));
        StubVoiceReader.hears(null, null, List.of(), null, null, null);
        for (int i = 0; i < 4; i++) {
            answer(worker, "shifts", "day")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("RULES"))
                    .andExpect(jsonPath("$.fields.shifts", contains("DAY")));
        }
        answer(worker, "expectedWage", "850 daily")
                .andExpect(jsonPath("$.fields.expectedWageMin").value(850))
                .andExpect(jsonPath("$.fields.wagePeriod").value("DAILY"));
    }

    private ResultActions answer(MockHttpSession worker, String question, String text) throws Exception {
        return mvc.perform(multipart(VOICE).param("transcript", text).param("question", question)
                .param("language", "bn").session(worker).with(csrf()));
    }

    private ResultActions read(MockHttpSession session, byte[] audio, String transcript, String language) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart(VOICE);
        if (audio != null) request.file(new MockMultipartFile("audio", "voice.wav", "audio/wav", audio));
        if (transcript != null) request.param("transcript", transcript);
        return mvc.perform(request.param("language", language).session(session).with(csrf())
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en"));
    }

    private MockHttpSession account(String role) throws Exception {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        jdbc.sql("INSERT INTO app_user (email, email_verified, password_hash, role) VALUES (:email, true, :hash, :role)")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).update();
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
        return session;
    }

    /** A silent 16 kHz mono 16-bit WAV. */
    private static byte[] wav(int seconds) {
        int dataBytes = seconds * 16_000 * 2;
        ByteBuffer wav = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + dataBytes)
                .put("WAVE".getBytes(StandardCharsets.US_ASCII)).put("fmt ".getBytes(StandardCharsets.US_ASCII))
                .putInt(16).putShort((short) 1).putShort((short) 1).putInt(16_000).putInt(32_000)
                .putShort((short) 2).putShort((short) 16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(dataBytes);
        return wav.array();
    }
}
