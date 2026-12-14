package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * M3-4 with M3-6 end to end: the person who got a chat message reports it, the admin sees it with the chat before it
 * and removes it (both people then see "removed"), or also suspends the sender; deleting an account takes the cases
 * about its chats away. Real HTTP API on a real PostgreSQL ({@link TestDatabase}); made-up people. Needs Docker
 * Desktop; skipped without it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.admin.email=" + MessageModerationFlowTests.ADMIN_EMAIL,
        "kaaj.admin.password=" + MessageModerationFlowTests.ADMIN_PASSWORD,
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class MessageModerationFlowTests {
    static final String ADMIN_EMAIL = "admin@test.kaaj";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String CHATS = "/api/v1/conversations";
    static final String CASES = "/api/v1/admin/cases";

    record Account(UUID id, String email, MockHttpSession session) {}

    record Chat(Account seeker, Account employer, UUID jobId, UUID chatId) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @Test
    void theOtherPersonReportsAMessageAndTheAdminRemovesItForBoth() throws Exception {
        Chat chat = chat("Karim Transport");
        send(chat.employer(), chat.chatId(), "You are shortlisted for the pickup driver job");
        send(chat.seeker(), chat.chatId(), "Thank you, when do I start?");
        UUID scam = messageId(send(chat.employer(), chat.chatId(), "Pay a registration fee of Tk 500 before you start"));

        // Only the person who got it can report it, once
        report(chat.employer().session(), scam, "ASKED_FOR_MONEY").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("report.own-message"));
        Account stranger = account("SEEKER");
        report(stranger.session(), scam, "ASKED_FOR_MONEY").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("message.not-found"));
        report(chat.seeker().session(), scam, "ASKED_FOR_MONEY").andExpect(status().isCreated());
        report(chat.seeker().session(), scam, "ASKED_FOR_MONEY").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report.message-duplicate"));

        // One report opens a case; the message is still there until an admin decides
        messages(chat.seeker(), chat.chatId()).andExpect(jsonPath("$.items[2].removed").value(false));
        Account admin = admin();
        String queue = mvc.perform(get(CASES).param("status", "OPEN").session(admin.session()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(queue, "$.items[?(@.subjectId == '" + scam + "')].id");
        assertThat(ids).hasSize(1);
        String caseId = ids.getFirst();
        List<String> previews = JsonPath.read(queue, "$.items[?(@.subjectId == '" + scam + "')].messagePreview");
        assertThat(previews).containsExactly("Pay a registration fee of Tk 500 before you start");

        mvc.perform(get(CASES + "/" + caseId).session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjectType").value("MESSAGE"))
                .andExpect(jsonPath("$.reportCount").value(1))
                .andExpect(jsonPath("$.findings[*].code", hasItem("money-request")))
                .andExpect(jsonPath("$.job").doesNotExist())
                .andExpect(jsonPath("$.message.body").value("Pay a registration fee of Tk 500 before you start"))
                .andExpect(jsonPath("$.message.sender.userId").value(chat.employer().id().toString()))
                .andExpect(jsonPath("$.message.sender.role").value("EMPLOYER"))
                .andExpect(jsonPath("$.message.sender.email").value(chat.employer().email()))
                .andExpect(jsonPath("$.message.recipient.role").value("SEEKER"))
                .andExpect(jsonPath("$.message.jobTitleBn").value("পিকআপ ড্রাইভার"))
                .andExpect(jsonPath("$.message.before", hasSize(2)))
                .andExpect(jsonPath("$.message.before[0].fromSender").value(true))
                .andExpect(jsonPath("$.message.before[1].body").value("Thank you, when do I start?"))
                .andExpect(jsonPath("$.reports[0].reason").value("ASKED_FOR_MONEY"));

        // A post decision doesn't fit a message case
        decide(admin, caseId, "REMOVE_POST", "Wrong decision").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("case.decision.required"));

        // Removed: both see that Kaaj removed it, without its text; it leaves the chat list's preview; audited
        decide(admin, caseId, "REMOVE_MESSAGE", "Asked the applicant for money.").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMOVED"))
                .andExpect(jsonPath("$.decision").value("REMOVE_MESSAGE"))
                .andExpect(jsonPath("$.message.removed").value(true));
        for (Account person : List.of(chat.seeker(), chat.employer())) {
            messages(person, chat.chatId())
                    .andExpect(jsonPath("$.items", hasSize(3)))
                    .andExpect(jsonPath("$.items[2].removed").value(true))
                    .andExpect(jsonPath("$.items[2].body").value(""));
            mvc.perform(get(CHATS).session(person.session()))
                    .andExpect(jsonPath("$[0].lastMessage").value("Thank you, when do I start?"));
        }
        assertThat(count("audit_log WHERE action = 'MESSAGE_REMOVED' AND target = :t", "message:" + scam)).isOne();
        report(chat.seeker().session(), scam, "OTHER").andExpect(status().isConflict());

        // The sender wasn't suspended: they can still write
        send(chat.employer(), chat.chatId(), "Sorry").andExpect(status().isCreated());
    }

    @Test
    void suspendingTheSenderRemovesTheMessageAndSignsThemOut() throws Exception {
        Chat chat = chat("Shady Ltd");
        UUID scam = messageId(send(chat.employer(), chat.chatId(), "Pay a registration fee of Tk 800 first"));
        report(chat.seeker().session(), scam, "ASKED_FOR_MONEY").andExpect(status().isCreated());

        Account admin = admin();
        String caseId = jdbc.sql("SELECT id::text FROM trust_case WHERE subject_type = 'MESSAGE' AND subject_id = :id")
                .param("id", scam).query(String.class).single();
        decide(admin, caseId, "SUSPEND_SENDER", "Asks applicants for money.").andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("SUSPEND_SENDER"))
                .andExpect(jsonPath("$.message.sender.active").value(false));

        assertThat(count("app_user WHERE status = 'SUSPENDED' AND id = :t", chat.employer().id())).isOne();
        mvc.perform(get(CHATS).session(chat.employer().session())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("auth.suspended"));
        // An employer's posts go offline with the account
        assertThat(jdbc.sql("SELECT status FROM job WHERE id = :id").param("id", chat.jobId()).query(String.class).single())
                .isEqualTo("BLOCKED");
        messages(chat.seeker(), chat.chatId()).andExpect(jsonPath("$.items[0].removed").value(true));
    }

    @Test
    void deletingAnAccountTakesTheCasesAboutItsChatsAway() throws Exception {
        Chat chat = chat("Gone Ltd");
        UUID scam = messageId(send(chat.employer(), chat.chatId(), "Pay a registration fee of Tk 300 first"));
        report(chat.seeker().session(), scam, "ASKED_FOR_MONEY").andExpect(status().isCreated());
        assertThat(count("trust_case WHERE subject_type = 'MESSAGE' AND subject_id = :t", scam)).isOne();

        mvc.perform(delete("/api/v1/admin/users/" + chat.seeker().id()).session(admin().session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Asked for the account to be removed\", \"blockSeconds\": 60}"))
                .andExpect(status().isNoContent());

        assertThat(count("trust_case WHERE subject_type = 'MESSAGE' AND subject_id = :t", scam)).isZero();
        assertThat(count("message WHERE id = :t", scam)).isZero();
    }

    // ------------------------------------------------------------------ helpers

    /** A shortlisted application and its open chat, made through the API. */
    private Chat chat(String business) throws Exception {
        Account seeker = account("SEEKER");
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "Md. Rakib Hasan", "phone": "01712-345678", "homeArea": "Tongi, Gazipur",
                                 "primaryOccupation": "driver", "experienceYears": 6, "openToWork": true}"""))
                .andExpect(status().isOk());
        Account owner = account("EMPLOYER");
        UUID employerId = jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, :name, 'SME') RETURNING id")
                .param("owner", owner.id()).param("name", business).query(UUID.class).single();
        UUID jobId = jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         hours, wage_min, wage_max, wage_period, latitude, longitude, area_name, status,
                                         published_at, expires_at)
                        VALUES (:employer, 'পিকআপ ড্রাইভার', 'Pickup driver', 'কাজ', 'Work', 'driver', '08:00-16:00',
                                15000, 20000, 'MONTHLY', 23.9, 90.4, 'Tongi', 'PUBLISHED', now(), now() + interval '30 days')
                        RETURNING id""")
                .param("employer", employerId).query(UUID.class).single();
        UUID applicationId = idOf(mvc.perform(post("/api/v1/seeker/applications").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":\"" + jobId + "\"}"))
                .andExpect(status().isCreated()));
        mvc.perform(post("/api/v1/employer/applications/" + applicationId + "/status").session(owner.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk());
        UUID chatId = idOf(mvc.perform(post(CHATS).session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"applicationId\":\"" + applicationId + "\"}"))
                .andExpect(status().isOk()));
        return new Chat(seeker, owner, jobId, chatId);
    }

    private Account account(String role) throws Exception {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@test.kaaj";
        jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role)""")
                .param("email", email).param("hash", PASSWORD_HASH).param("role", role).update();
        return signIn(email, PASSWORD);
    }

    private Account admin() throws Exception {
        return signIn(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private Account signIn(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk());
        UUID id = jdbc.sql("SELECT id FROM app_user WHERE email = :email").param("email", email).query(UUID.class).single();
        return new Account(id, email, session);
    }

    private ResultActions send(Account account, UUID chatId, String body) throws Exception {
        return mvc.perform(post(CHATS + "/" + chatId + "/messages").session(account.session()).with(csrf())
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"%s\"}".formatted(body)))
                .andExpect(status().isCreated());
    }

    private ResultActions messages(Account account, UUID chatId) throws Exception {
        return mvc.perform(get(CHATS + "/" + chatId + "/messages").session(account.session())).andExpect(status().isOk());
    }

    private ResultActions report(MockHttpSession session, UUID messageId, String reason) throws Exception {
        return mvc.perform(post("/api/v1/reports").session(session).with(csrf())
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON)
                .content("{\"subjectType\":\"MESSAGE\",\"subjectId\":\"%s\",\"reason\":\"%s\"}".formatted(messageId, reason)));
    }

    private ResultActions decide(Account admin, String caseId, String decision, String note) throws Exception {
        return mvc.perform(post(CASES + "/" + caseId + "/decision").session(admin.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"%s\",\"note\":\"%s\"}".formatted(decision, note)));
    }

    private long count(String fromWhere, Object target) {
        return jdbc.sql("SELECT count(*) FROM " + fromWhere).param("t", target).query(Long.class).single();
    }

    private static UUID messageId(ResultActions result) throws Exception {
        return idOf(result);
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }
}
