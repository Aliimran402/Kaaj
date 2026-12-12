package app.kaaj.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import app.kaaj.TestDatabase;
import app.kaaj.identity.Role;
import app.kaaj.shared.ApiException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/** After an admin deletes an account: the email to the person, and the block on signing up again with that email. */
@SpringBootTest(properties = {
        "KAAJ_DEV_MAIL_LOG_ONLY=false", "MAIL_USERNAME=sender@example.test",
        "DB_PASSWORD=unused", "KAAJ_CODE_SECRET=test-secret-for-deletion-notices",
        "spring.docker.compose.enabled=false"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
class AccountDeletionNoticeTests {
    static final String PASSWORD = "Secret@123";
    static final String HASH = new BCryptPasswordEncoder().encode(PASSWORD);

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired AuthService auth;
    @Autowired EmailBlocks blocks;
    @MockitoBean JavaMailSender mail;

    @BeforeEach
    void createRealMimeMessages() {
        var factory = new JavaMailSenderImpl();
        when(mail.createMimeMessage()).thenAnswer(invocation -> factory.createMimeMessage());
    }

    @Test
    void theDeletedPersonIsEmailedTheReasonAndHowLongTheEmailIsBlocked() throws Exception {
        MockHttpSession admin = signIn(account("admin-" + UUID.randomUUID() + "@example.test", "ADMIN"));
        String email = "seeker-" + UUID.randomUUID() + "@example.test";
        UUID seeker = insert(email, "SEEKER");

        deleteUser(admin, seeker, "Uploaded a <b>forged</b> licence\\nBRTA confirmed it", 5400)
                .andExpect(status().isNoContent());

        MimeMessage message = sentTo(email);
        assertThat(message.getSubject()).isEqualTo("Your Kaaj account was deleted / আপনার Kaaj অ্যাকাউন্ট মুছে ফেলা হয়েছে");
        assertThat(((InternetAddress) message.getFrom()[0]).getAddress()).isEqualTo("sender@example.test");
        var parts = (MimeMultipart) message.getContent();
        String plain = (String) parts.getBodyPart(0).getContent();
        String html = (String) parts.getBodyPart(1).getContent();
        assertThat(plain).contains("Uploaded a <b>forged</b> licence\nBRTA confirmed it",
                "for 1 hour 30 minutes, until", "আগামী ১ ঘণ্টা ৩০ মিনিট", "(Dhaka time)");
        // An admin's text is never markup in the HTML email; its line breaks stay
        assertThat(html).contains("Uploaded a &lt;b&gt;forged&lt;/b&gt; licence<br>BRTA confirmed it")
                .doesNotContain("<b>forged</b>")
                .contains("<strong>1 hour 30 minutes</strong>", "<strong>১ ঘণ্টা ৩০ মিনিট</strong>");
    }

    @Test
    void theEmailCantMakeANewAccountUntilTheBlockEndsWithEmailOrGoogle() throws Exception {
        MockHttpSession admin = signIn(account("admin-" + UUID.randomUUID() + "@example.test", "ADMIN"));
        String name = "rahim.uddin." + UUID.randomUUID().toString().substring(0, 8);
        String email = name + "@gmail.com";
        UUID seeker = insert(email, "SEEKER");
        deleteUser(admin, seeker, "Asked us to delete the account", 600).andExpect(status().isNoContent());

        // 10 minutes, less the moment the test took: rounded up, still "10 minutes"
        register(email, "en").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("auth.email.blocked"))
                .andExpect(jsonPath("$.detail").value("You have been banned by an admin. Try again after 10 minutes."));
        register(email, "bn").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("একজন প্রশাসক আপনাকে নিষিদ্ধ করেছেন। ১০ মিনিট পর আবার চেষ্টা করুন।"));
        // Gmail ignores dots and "+anything": still the same mailbox
        register(name.replace(".", "").toUpperCase() + "+again@googlemail.com", "en")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("auth.email.blocked"));
        assertThatThrownBy(() -> auth.signInWithGoogle(new GoogleIdentity(UUID.randomUUID().toString(), email, true, null), Role.SEEKER))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.code()).isEqualTo("auth.email.blocked");
                    // The Google redirect tells the login page how long is left
                    assertThat(GoogleLoginSuccessHandler.failureUrl("/login", ex))
                            .isEqualTo("/login?error=auth.email.blocked&wait=600");
                });
        // Without a role yet, Google still says "blocked" first, not "create an account"
        assertThatThrownBy(() -> auth.signInWithGoogle(new GoogleIdentity(UUID.randomUUID().toString(), email, true, null), null))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("auth.email.blocked"));
        // Anyone else signs up as usual
        register("someone-" + UUID.randomUUID() + "@example.test", "en").andExpect(status().isAccepted());

        // Once the block is over the email works again, and the sweep removes its hash from the audit row
        jdbc.sql("""
                UPDATE audit_log SET details = jsonb_set(details, '{blockedUntil}', to_jsonb('2026-01-01T00:00:00Z'::text))
                WHERE action = 'USER_DELETED' AND target = :t""").param("t", "user:" + seeker).update();
        register(email, "en").andExpect(status().isAccepted());
        blocks.forgetEndedBlocks();
        assertThat(jdbc.sql("SELECT details->>'emailKey' FROM audit_log WHERE action = 'USER_DELETED' AND target = :t")
                .param("t", "user:" + seeker).query(String.class).optional()).isEmpty();
    }

    @Test
    void aMailProblemDoesNotUndoTheDeletion() throws Exception {
        MockHttpSession admin = signIn(account("admin-" + UUID.randomUUID() + "@example.test", "ADMIN"));
        UUID seeker = insert("seeker-" + UUID.randomUUID() + "@example.test", "SEEKER");
        doThrow(new MailSendException("Temporary test failure")).when(mail).send(any(MimeMessage.class));

        deleteUser(admin, seeker, "Duplicate account of the same person", 30).andExpect(status().isNoContent());

        verify(mail, timeout(5000)).send(any(MimeMessage.class));
        assertThat(jdbc.sql("SELECT count(*) FROM app_user WHERE id = :id").param("id", seeker).query(Long.class).single())
                .isZero();
    }

    @Test
    void theTimeLeftIsInSecondsUnderAMinuteOtherwiseInMinutesRoundedUp() {
        java.time.Instant now = java.time.Instant.parse("2026-12-12T15:00:00Z");
        assertThat(left(now, now.plusMillis(29_200))).isEqualTo("30 seconds");
        assertThat(left(now, now.plusMillis(59_400))).isEqualTo("1 minute");
        assertThat(left(now, now.plusSeconds(61))).isEqualTo("2 minutes");
        assertThat(left(now, now.plusSeconds(90 * 60))).isEqualTo("1 hour 30 minutes");
        assertThat(left(now, now.plusSeconds(86_390))).isEqualTo("1 day");
        assertThat(EmailBlocks.duration(EmailBlocks.waitLeft(now.plusSeconds(720), now), java.util.Locale.forLanguageTag("bn")))
                .isEqualTo("১২ মিনিট");
        assertThat(GoogleLoginSuccessHandler.failureUrl("/login", ApiException.forbidden("auth.google.link")))
                .isEqualTo("/login?error=auth.google.link");
    }

    private static String left(java.time.Instant now, java.time.Instant until) {
        return EmailBlocks.duration(EmailBlocks.waitLeft(until, now), java.util.Locale.ENGLISH);
    }

    @Test
    void gmailSpellingsOfOneMailboxAreTheSame() {
        assertThat(EmailBlocks.canonical(" Rahim.Uddin+jobs@GoogleMail.com ")).isEqualTo("rahimuddin@gmail.com");
        assertThat(EmailBlocks.canonical("rahim.uddin@example.com")).isEqualTo("rahim.uddin@example.com");
        assertThat(blocks.key("r.a.h.i.m@gmail.com")).isEqualTo(blocks.key("rahim+x@gmail.com"))
                .isNotEqualTo(blocks.key("rahim@example.com"));
    }

    // ------------------------------------------------------------------ helpers

    private MimeMessage sentTo(String email) throws Exception {
        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, timeout(5000).atLeastOnce()).send(sent.capture());
        List<MimeMessage> mine = sent.getAllValues().stream().filter(m -> {
            try {
                return ((InternetAddress) m.getAllRecipients()[0]).getAddress().equals(email);
            } catch (Exception e) {
                return false;
            }
        }).toList();
        assertThat(mine).hasSize(1);
        mine.getFirst().saveChanges();
        return mine.getFirst();
    }

    private ResultActions deleteUser(MockHttpSession admin, UUID id, String reason, long seconds) throws Exception {
        return mvc.perform(delete("/api/v1/admin/users/" + id).session(admin).with(csrf())
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"%s\", \"blockSeconds\": %d}".formatted(reason, seconds)));
    }

    private ResultActions register(String email, String language) throws Exception {
        return mvc.perform(post("/api/v1/auth/register").session(new MockHttpSession()).with(csrf())
                .header(HttpHeaders.ACCEPT_LANGUAGE, language).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"role\":\"SEEKER\"}".formatted(email, PASSWORD)));
    }

    private String account(String email, String role) {
        insert(email, role);
        return email;
    }

    private UUID insert(String email, String role) {
        return jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, :hash, :role) RETURNING id""")
                .param("email", email).param("hash", HASH).param("role", role).query(UUID.class).single();
    }

    private MockHttpSession signIn(String email) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
        return session;
    }
}
