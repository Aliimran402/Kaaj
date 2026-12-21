package app.kaaj.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

class MailDeliveryTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> apiKey = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            apiKey.set(exchange.getRequestHeaders().getFirst("api-key"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"id\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void autoProviderSelectsResendThenBrevoThenSmtp() {
        assertThat(delivery("auto", "a@b.test", "re_123", "").resolveProvider()).isEqualTo(MailDelivery.Provider.RESEND);
        assertThat(delivery("auto", "a@b.test", "", "xkeysib-123").resolveProvider()).isEqualTo(MailDelivery.Provider.BREVO);
        assertThat(delivery("auto", "a@b.test", "", "").resolveProvider()).isEqualTo(MailDelivery.Provider.SMTP);
    }

    @Test
    void sendsEmailViaResendApiOverHttp() {
        MailDelivery mailer = delivery("resend", "noreply@kaaj.test", "re_secret", "");
        mailer.send(new MailDelivery.Message("worker@example.test", "Kaaj code", "Code: 123456", "<p>123456</p>"));

        assertThat(path.get()).isEqualTo("/resend");
        assertThat(auth.get()).isEqualTo("Bearer re_secret");
        assertThat(body.get()).contains("Kaaj <noreply@kaaj.test>", "worker@example.test", "Kaaj code", "123456");
    }

    @Test
    void sendsEmailViaBrevoApiOverHttp() {
        MailDelivery mailer = delivery("brevo", "Kaaj <sender@kaaj.test>", "", "xkeysib-secret");
        mailer.send(new MailDelivery.Message("worker@example.test", "Kaaj code", "Code: 654321", "<p>654321</p>"));

        assertThat(path.get()).isEqualTo("/brevo");
        assertThat(apiKey.get()).isEqualTo("xkeysib-secret");
        assertThat(body.get()).contains("\"email\":\"sender@kaaj.test\"", "worker@example.test", "textContent", "654321");
    }

    @Test
    void mapsHttpFailureToMailSendExceptionSoRegistrationRollsBack() {
        status.set(502);
        MailDelivery mailer = delivery("brevo", "sender@kaaj.test", "", "xkeysib-secret");
        assertThatThrownBy(() -> mailer.send(new MailDelivery.Message("w@e.test", "Subj", "Text", "<p>Html</p>")))
                .isInstanceOf(MailSendException.class);
    }

    @Test
    void rejectsMissingSenderOrMissingApiKey() {
        MailDelivery noFrom = delivery("resend", "", "re_secret", "");
        assertThatThrownBy(() -> noFrom.send(new MailDelivery.Message("w@e.test", "S", "T", "H")))
                .isInstanceOf(MailPreparationException.class);

        MailDelivery noKey = delivery("brevo", "sender@kaaj.test", "", "");
        assertThatThrownBy(() -> noKey.send(new MailDelivery.Message("w@e.test", "S", "T", "H")))
                .isInstanceOf(MailPreparationException.class);
    }

    private MailDelivery delivery(String provider, String from, String resendKey, String brevoKey) {
        var smtp = new StaticListableBeanFactory().getBeanProvider(JavaMailSender.class);
        return new MailDelivery(smtp, RestClient.create(), provider, from, resendKey, brevoKey,
                baseUrl + "/resend", baseUrl + "/brevo");
    }
}
