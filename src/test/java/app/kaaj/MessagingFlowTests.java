package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.credential.CredentialExpiring;
import app.kaaj.employer.EmployerRejected;
import app.kaaj.employer.EmployerVerified;
import app.kaaj.matching.NewMatchesFound;
import app.kaaj.shared.DocumentCode;
import app.kaaj.trust.JobRemovedAsScam;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Feature M3-4 end to end: chat between an employer and a shortlisted job seeker with contacts hidden, and the
 * notifications other modules' events make (they arrive a moment after the commit, so the tests wait for them). Real
 * HTTP API (sessions, CSRF) on a real PostgreSQL ({@link TestDatabase}). Needs Docker Desktop; skipped without it.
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
class MessagingFlowTests {
    static final String PASSWORD = "Secret@123";
    static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    static final String CHATS = "/api/v1/conversations";
    static final String NOTIFICATIONS = "/api/v1/notifications";

    record Account(UUID id, String email, MockHttpSession session) {}

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transaction;

    // ------------------------------------------------------------------ the whole feature

    @Test
    void anEmployerShortlistsAndBothSidesChatWithThePhoneNumberHiddenAndAreToldOfEverything() throws Exception {
        Account rakib = seekerWithProfile("Md. Rakib Hasan", "driver", null, null, true);
        Account sumon = seekerWithProfile("Sumon Mia", "driver", null, null, true);
        Account karim = account("EMPLOYER");
        UUID jobId = job(employer(karim, "Karim Transport"), "পিকআপ ড্রাইভার", "driver");

        // 1. Two applicants: one notification for the post, its count going up
        UUID applicationId = idOf(apply(rakib, jobId));
        apply(sumon, jobId);
        awaitNotification(karim, "APPLICATION_RECEIVED");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> mvc.perform(get(NOTIFICATIONS).session(karim.session()))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].params.count").value(2))
                .andExpect(jsonPath("$.items[0].params.jobTitleBn").value("পিকআপ ড্রাইভার"))
                .andExpect(jsonPath("$.items[0].link").value("/employer/jobs/" + jobId + "/applicants"))
                .andExpect(jsonPath("$.items[0].read").value(false)));

        // 2. No chat before the shortlist
        open(rakib, applicationId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat.not-open"));

        // 3. Viewed, then shortlisted: one notification for the application, showing the latest status. Shortlisting
        //    opens the chat for both, and the notification leads to it.
        mvc.perform(get("/api/v1/employer/applications/" + applicationId).session(karim.session())).andExpect(status().isOk());
        decide(karim, applicationId, "SHORTLISTED");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> mvc.perform(get(NOTIFICATIONS).session(rakib.session()))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].type").value("APPLICATION_STATUS"))
                .andExpect(jsonPath("$.items[0].params.status").value("SHORTLISTED"))
                .andExpect(jsonPath("$.items[0].params.employerName").value("Karim Transport"))
                .andExpect(jsonPath("$.items[0].link", containsString("/messages/"))));
        mvc.perform(get(CHATS).session(rakib.session()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].otherName").value("Karim Transport"))
                .andExpect(jsonPath("$[0].lastMessage").doesNotExist());

        // 4. Both open the same conversation, each seeing the other by name, never a number
        UUID chatId = idOf(open(karim, applicationId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otherName").value("Md. Rakib Hasan"))
                .andExpect(jsonPath("$.otherRole").value("SEEKER"))
                .andExpect(jsonPath("$.open").value(true))
                .andExpect(jsonPath("$.jobTitleBn").value("পিকআপ ড্রাইভার")));
        open(rakib, applicationId)
                .andExpect(jsonPath("$.id").value(chatId.toString()))
                .andExpect(jsonPath("$.otherName").value("Karim Transport"))
                .andExpect(jsonPath("$.otherRole").value("EMPLOYER"));

        // 5. A phone number and WhatsApp are hidden before the message is stored
        send(karim, chatId, "Come on Sunday 10 am. Call 01712-345678 or WhatsApp me")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.masked").value(true))
                .andExpect(jsonPath("$.body", not(containsString("345678"))))
                .andExpect(jsonPath("$.body", containsString("Come on Sunday 10 am.")));
        assertThat(jdbc.sql("SELECT body FROM message WHERE conversation_id = :id").param("id", chatId)
                .query(String.class).single()).doesNotContain("01712").doesNotContain("345678");
        send(karim, chatId, "Bring your licence").andExpect(jsonPath("$.masked").value(false));

        // 6. The job seeker: one unread conversation and one message notification (for two messages)
        mvc.perform(get(NOTIFICATIONS + "/unread-count").session(rakib.session()))
                .andExpect(jsonPath("$.messages").value(1));
        awaitNotification(rakib, "MESSAGE");
        mvc.perform(get(NOTIFICATIONS).session(rakib.session()))
                .andExpect(jsonPath("$.items[0].type").value("MESSAGE"))
                .andExpect(jsonPath("$.items[0].params.name").value("Karim Transport"))
                .andExpect(jsonPath("$.items[0].params.count").value(2))
                .andExpect(jsonPath("$.items[0].params.preview").value("Bring your licence"))
                .andExpect(jsonPath("$.items[0].link").value("/messages/" + chatId));
        mvc.perform(get(CHATS).session(rakib.session()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].unread").value(2))
                .andExpect(jsonPath("$[0].lastMessage").value("Bring your licence"))
                .andExpect(jsonPath("$[0].lastMine").value(false));

        // 7. Reading the conversation reads its notification too
        mvc.perform(get(CHATS + "/" + chatId + "/messages").session(rakib.session()))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.items[1].body").value("Bring your licence"))
                .andExpect(jsonPath("$.olderCursor").doesNotExist());
        mvc.perform(post(CHATS + "/" + chatId + "/read").session(rakib.session()).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get(NOTIFICATIONS + "/unread-count").session(rakib.session()))
                .andExpect(jsonPath("$.messages").value(0))
                .andExpect(jsonPath("$.notifications").value(1));   // the shortlist one is still unread

        // 8. The reply reaches the employer
        send(rakib, chatId, "Thank you, I will come").andExpect(status().isCreated());
        mvc.perform(get(CHATS).session(karim.session()))
                .andExpect(jsonPath("$[0].unread").value(1))
                .andExpect(jsonPath("$[0].otherName").value("Md. Rakib Hasan"));

        // 9. "Not selected" closes the chat: still readable, no new messages
        decide(karim, applicationId, "NOT_SELECTED");
        send(rakib, chatId, "Hello?").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat.closed"));
        mvc.perform(get(CHATS + "/" + chatId).session(rakib.session())).andExpect(jsonPath("$.open").value(false));
        mvc.perform(get(CHATS + "/" + chatId + "/messages").session(rakib.session()))
                .andExpect(jsonPath("$.items", hasSize(3)));

        // 10. Read all
        mvc.perform(post(NOTIFICATIONS + "/read-all").session(rakib.session()).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(NOTIFICATIONS + "/unread-count").session(rakib.session())).andExpect(jsonPath("$.notifications").value(0));
    }

    // ------------------------------------------------------------------ rules

    @Test
    void onlyTheTwoPeopleInAConversationReachItAndMessagesAreChecked() throws Exception {
        Account seeker = seekerWithProfile("Rahim Mia", "driver", null, null, true);
        Account owner = account("EMPLOYER");
        UUID jobId = job(employer(owner, "Owner Ltd"), "ড্রাইভার", "driver");
        UUID applicationId = idOf(apply(seeker, jobId));
        decide(owner, applicationId, "SHORTLISTED");
        UUID chatId = idOf(open(seeker, applicationId));

        Account otherSeeker = seekerWithProfile("Nosy Seeker", "driver", null, null, true);
        Account otherEmployer = account("EMPLOYER");
        employer(otherEmployer, "Nosy Ltd");
        for (Account stranger : List.of(otherSeeker, otherEmployer)) {
            open(stranger, applicationId).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("application.not-found"));
            mvc.perform(get(CHATS + "/" + chatId).session(stranger.session())).andExpect(status().isNotFound());
            mvc.perform(get(CHATS + "/" + chatId + "/messages").session(stranger.session())).andExpect(status().isNotFound());
            send(stranger, chatId, "hi").andExpect(status().isNotFound());
            mvc.perform(get(CHATS).session(stranger.session())).andExpect(jsonPath("$", hasSize(0)));
        }
        mvc.perform(get(CHATS)).andExpect(status().isUnauthorized());
        mvc.perform(get(NOTIFICATIONS)).andExpect(status().isUnauthorized());
        mvc.perform(post(CHATS + "/" + chatId + "/messages").session(seeker.session())   // no CSRF token
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"hi\"}"))
                .andExpect(status().isForbidden());

        send(seeker, chatId, "   ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("chat.message.empty"));
        send(seeker, chatId, "a".repeat(1001)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("chat.message.too-long"))
                .andExpect(jsonPath("$.detail").value("A message can be at most 1,000 characters."));
        open(seeker, UUID.randomUUID()).andExpect(status().isNotFound());

        // Someone else's notification is not found; the owner's is read
        awaitNotification(owner, "APPLICATION_RECEIVED");
        UUID notificationId = UUID.fromString(JsonPath.read(mvc.perform(get(NOTIFICATIONS).session(owner.session()))
                .andReturn().getResponse().getContentAsString(), "$.items[0].id"));
        mvc.perform(post(NOTIFICATIONS + "/" + notificationId + "/read").session(seeker.session()).with(csrf()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("notification.not-found"));
        mvc.perform(post(NOTIFICATIONS + "/" + notificationId + "/read").session(owner.session()).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get(NOTIFICATIONS).session(owner.session())).andExpect(jsonPath("$.items[0].read").value(true));

        // Twenty messages a minute, then wait
        for (int i = 0; i < 20; i++) send(owner, chatId, "message " + i).andExpect(status().isCreated());
        send(owner, chatId, "one too many").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("chat.too-fast"));
        mvc.perform(get(CHATS + "/" + chatId + "/messages").session(seeker.session()))
                .andExpect(jsonPath("$.items", hasSize(20)));
    }

    @Test
    void newMatchingJobsFromMatchingReachTheJobSeekersItChoseOnce() throws Exception {
        // The post is in Tongi (23.9, 90.4); matching (M3-1) chose two job seekers for it
        Account near = seekerWithProfile("Near Electrician", "electrician", 23.88, 90.40, true);   // ~2 km
        Account noMapPoint = seekerWithProfile("Somewhere Electrician", "electrician", null, null, true);
        Account notChosen = seekerWithProfile("Other Electrician", "electrician", 23.88, 90.40, true);
        Account employer = account("EMPLOYER");
        UUID jobId = job(employer(employer, "Tongi Electric"), "ইলেকট্রিশিয়ান", "electrician");

        publish(new NewMatchesFound(jobId, List.of(near.id(), noMapPoint.id()), Instant.now()));

        awaitNotification(near, "JOB_MATCH");
        awaitNotification(noMapPoint, "JOB_MATCH");
        mvc.perform(get(NOTIFICATIONS).session(near.session()))
                .andExpect(jsonPath("$.items[0].params.jobTitleBn").value("ইলেকট্রিশিয়ান"))
                .andExpect(jsonPath("$.items[0].params.employerName").value("Tongi Electric"))
                .andExpect(jsonPath("$.items[0].params.areaName").value("Tongi"))
                .andExpect(jsonPath("$.items[0].params.km").value(2.2))
                .andExpect(jsonPath("$.items[0].link").value("/jobs/" + jobId));
        mvc.perform(get(NOTIFICATIONS).session(noMapPoint.session()))
                .andExpect(jsonPath("$.items[0].params.km").doesNotExist());
        for (Account nobody : List.of(notChosen, employer)) assertThat(count(nobody, "JOB_MATCH")).isZero();

        // Announced again: nobody is told twice about one post, read or not
        mvc.perform(post(NOTIFICATIONS + "/read-all").session(near.session()).with(csrf()));
        publish(new NewMatchesFound(jobId, List.of(near.id()), Instant.now()));
        Thread.sleep(1500);
        assertThat(count(near, "JOB_MATCH")).isEqualTo(1);
    }

    @Test
    void documentRemindersAndVerificationResultsBecomeNotifications() throws Exception {
        Account driver = seekerWithProfile("Licence Holder", "driver", null, null, true);
        UUID documentId = UUID.randomUUID();
        publish(new CredentialExpiring(driver.id(), documentId, List.of(new DocumentCode("DRIVING_LIGHT")),
                LocalDate.of(2027, 1, 10)));
        awaitNotification(driver, "DOCUMENT_EXPIRING");
        mvc.perform(get(NOTIFICATIONS).session(driver.session()))
                .andExpect(jsonPath("$.items[0].params.codes[0]").value("DRIVING_LIGHT"))
                .andExpect(jsonPath("$.items[0].params.expiresOn").value("2027-01-10"))
                .andExpect(jsonPath("$.items[0].link").value("/seeker/documents"));

        Account approved = account("EMPLOYER");
        Account rejected = account("EMPLOYER");
        publish(new EmployerVerified(employer(approved, "Good Ltd"), approved.id(), Instant.now()));
        publish(new EmployerRejected(employer(rejected, "Unclear Ltd"), rejected.id(), "The trade licence is unreadable",
                Instant.now()));
        awaitNotification(approved, "EMPLOYER_VERIFIED");
        awaitNotification(rejected, "EMPLOYER_REJECTED");
        mvc.perform(get(NOTIFICATIONS).session(rejected.session()))
                .andExpect(jsonPath("$.items[0].params.reason").value("The trade licence is unreadable"))
                .andExpect(jsonPath("$.items[0].link").value("/employer/profile"));
    }

    @Test
    void theEmployerHearsOfAWithdrawalAndApplicantsAreWarnedOfAPostRemovedAsAScam() throws Exception {
        Account seeker = seekerWithProfile("Sumi Akter", "driver", null, null, true);
        Account employer = account("EMPLOYER");
        UUID employerId = employer(employer, "Fake Jobs Ltd");
        UUID jobId = job(employerId, "ড্রাইভার", "driver");
        UUID applicationId = idOf(apply(seeker, jobId));
        mvc.perform(post("/api/v1/seeker/applications/" + applicationId + "/withdraw").session(seeker.session()).with(csrf()))
                .andExpect(status().isOk());
        awaitNotification(employer, "APPLICATION_WITHDRAWN");
        mvc.perform(get(NOTIFICATIONS).session(employer.session()))
                .andExpect(jsonPath("$.items[0].params.name").value("Sumi Akter"));

        publish(new JobRemovedAsScam(jobId, employerId));
        awaitNotification(seeker, "JOB_REMOVED");
        mvc.perform(get(NOTIFICATIONS).session(seeker.session()).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(jsonPath("$.items[0].params.jobTitleBn").value("ড্রাইভার"));
    }

    @Test
    void theLiveStreamOpensForASignedInPerson() throws Exception {
        Account seeker = account("SEEKER");
        mvc.perform(get("/api/v1/events").session(seeker.session()).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/events").accept(MediaType.TEXT_EVENT_STREAM)).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private void publish(Object event) {
        transaction.executeWithoutResult(status -> events.publishEvent(event));
    }

    private void awaitNotification(Account account, String type) {
        await().atMost(Duration.ofSeconds(10)).until(() -> count(account, type) > 0);
    }

    private int count(Account account, String type) {
        return jdbc.sql("SELECT count(*) FROM notification WHERE user_id = :user AND type = :type")
                .params(Map.of("user", account.id(), "type", type)).query(Integer.class).single();
    }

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
    private Account seekerWithProfile(String name, String occupation, Double latitude, Double longitude,
                                      boolean openToWork) throws Exception {
        Account seeker = account("SEEKER");
        String point = latitude == null ? "" : "\"homeLatitude\": %s, \"homeLongitude\": %s,".formatted(latitude, longitude);
        mvc.perform(put("/api/v1/seeker/profile").session(seeker.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"fullName": "%s", "phone": "01712-345678", "homeArea": "Tongi, Gazipur", %s
                                 "primaryOccupation": "%s", "experienceYears": 6, "openToWork": %s}"""
                                .formatted(name, point, occupation, openToWork)))
                .andExpect(status().isOk());
        return seeker;
    }

    private UUID employer(Account owner, String name) {
        return jdbc.sql("INSERT INTO employer (owner_id, name, kind) VALUES (:owner, :name, 'SME') RETURNING id")
                .param("owner", owner.id()).param("name", name).query(UUID.class).single();
    }

    /** A live post in Tongi, written straight into the database. */
    private UUID job(UUID employerId, String title, String occupation) {
        return jdbc.sql("""
                        INSERT INTO job (employer_id, title_bn, title_en, description_bn, description_en, occupation_code,
                                         hours, wage_min, wage_max, wage_period, latitude, longitude, area_name, status,
                                         published_at, expires_at)
                        VALUES (:employer, :title, 'Worker', 'কাজ', 'Work', :occupation, '08:00-18:00', 15000, 20000,
                                'MONTHLY', 23.9, 90.4, 'Tongi', 'PUBLISHED', now(), now() + interval '30 days')
                        RETURNING id""")
                .param("employer", employerId).param("title", title).param("occupation", occupation)
                .query(UUID.class).single();
    }

    private ResultActions apply(Account seeker, UUID jobId) throws Exception {
        return mvc.perform(post("/api/v1/seeker/applications").session(seeker.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":\"" + jobId + "\"}"))
                .andExpect(status().isCreated());
    }

    private void decide(Account employer, UUID applicationId, String status) throws Exception {
        mvc.perform(post("/api/v1/employer/applications/" + applicationId + "/status").session(employer.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"%s\"}".formatted(status)))
                .andExpect(status().isOk());
    }

    private ResultActions open(Account account, UUID applicationId) throws Exception {
        return mvc.perform(post(CHATS).session(account.session()).with(csrf()).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                .contentType(MediaType.APPLICATION_JSON).content("{\"applicationId\":\"" + applicationId + "\"}"));
    }

    private ResultActions send(Account account, UUID chatId, String body) throws Exception {
        String json = "{\"body\":\"%s\"}".formatted(body);
        return mvc.perform(post(CHATS + "/" + chatId + "/messages").session(account.session()).with(csrf())
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }
}
