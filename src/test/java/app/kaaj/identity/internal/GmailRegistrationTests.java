package app.kaaj.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.regex.Pattern;
import app.kaaj.TestDatabase;
import app.kaaj.identity.Role;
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
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = {
        "KAAJ_DEV_MAIL_LOG_ONLY=false", "MAIL_USERNAME=sender@example.test",
        "DB_PASSWORD=unused", "KAAJ_CODE_SECRET=test-secret-for-registration",
        "spring.docker.compose.enabled=false"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
class GmailRegistrationTests {
    @Autowired MockMvc mvc;
    @Autowired AuthService auth;
    @MockitoBean JavaMailSender mail;

    @BeforeEach
    void createRealMimeMessages() {
        var factory = new JavaMailSenderImpl();
        when(mail.createMimeMessage()).thenAnswer(invocation -> factory.createMimeMessage());
    }

    @Test
    void aDeliveredCodeVerifiesTheAddressAndReturningUsersOnlyNeedTheirPassword() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String login = "{\"email\":\"%s\",\"password\":\"Secret@123\"}".formatted(email);
        String registration = "{\"email\":\"%s\",\"password\":\"Secret@123\",\"role\":\"SEEKER\"}".formatted(email);
        var browser = new MockHttpSession();
        submit(browser, "/register", registration).andExpect(status().isAccepted());
        submit(browser, "/login", login).andExpect(status().isForbidden());
        submit(browser, "/register", registration.replace("Secret@123", "different-password"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("auth.code.retry-registration"));
        String code = deliveredCode(email);
        submit(browser, "/verify-email", "{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/me").session(browser)).andExpect(status().isOk());
        submit(new MockHttpSession(), "/login", login).andExpect(status().isOk());
    }

    @Test
    void googleSignupHonorsTheOwnersRoleAndDiscardsUnverifiedCredentials() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var browser = new MockHttpSession();
        String registration = "{\"email\":\"%s\",\"password\":\"Secret@123\",\"role\":\"EMPLOYER\"}".formatted(email);
        submit(browser, "/register", registration).andExpect(status().isAccepted());
        String code = deliveredCode(email);

        AppUser owner = auth.signInWithGoogle(new GoogleIdentity(UUID.randomUUID().toString(), email, true, "example.test"), Role.SEEKER);
        assertThat(owner.getRole()).isEqualTo(Role.SEEKER);
        assertThat(owner.isEmailVerified()).isTrue();
        submit(browser, "/login", "{\"email\":\"%s\",\"password\":\"Secret@123\"}".formatted(email))
                .andExpect(status().isUnauthorized());
        submit(browser, "/verify-email", "{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code))
                .andExpect(status().isBadRequest());
    }

    @Test
    void smtpFailureLeavesTheUserFreeToRetryImmediately() throws Exception {
        var browser = new MockHttpSession();
        String registration = "{\"email\":\"%s@example.test\",\"password\":\"Secret@123\",\"role\":\"EMPLOYER\"}".formatted(UUID.randomUUID());
        doThrow(new MailSendException("Temporary test failure")).doNothing().when(mail).send(any(MimeMessage.class));
        submit(browser, "/register", registration).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("auth.code.delivery"));
        submit(browser, "/register", registration).andExpect(status().isAccepted());
    }

    private String deliveredCode(String email) throws Exception {
        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, atLeastOnce()).send(sent.capture());
        var message = sent.getValue();
        message.saveChanges();
        assertThat(((InternetAddress) message.getFrom()[0]).getAddress()).isEqualTo("sender@example.test");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo(email);
        assertThat(message.isMimeType("multipart/alternative")).isTrue();
        var alternatives = (MimeMultipart) message.getContent();
        assertThat(alternatives.getCount()).isEqualTo(2);
        var plain = alternatives.getBodyPart(0);
        var html = alternatives.getBodyPart(1);
        assertThat(plain.isMimeType("text/plain")).isTrue();
        assertThat(html.isMimeType("text/html")).isTrue();
        var match = Pattern.compile("\\b[0-9]{6}\\b").matcher((String) plain.getContent());
        assertThat(match.find()).isTrue();
        String code = match.group();
        assertThat((String) html.getContent()).contains(">" + code + "<", "10 minutes", "যাচাই কোড").doesNotContain("{{code}}");
        assertThat(message.getSubject()).doesNotContain(code);
        return code;
    }

    private ResultActions submit(MockHttpSession session, String path, String json) throws Exception {
        return mvc.perform(post("/api/v1/auth" + path).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
