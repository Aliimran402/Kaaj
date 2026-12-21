package app.kaaj.identity.internal;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Sends transactional emails over SMTP (local / paid hosts) or HTTPS APIs (Resend or Brevo over port 443, for hosts
 * like Render Free that block outbound SMTP ports 465 and 587).
 * <p>
 * Configured by {@code kaaj.mail.provider}: {@code smtp} (default), {@code resend}, {@code brevo}, or {@code auto}
 * (picks Resend if {@code RESEND_API_KEY} is set, else Brevo if {@code BREVO_API_KEY} is set, else SMTP).
 */
@Component
class MailDelivery {
    private static final String UTF8 = StandardCharsets.UTF_8.name();

    enum Provider { SMTP, RESEND, BREVO }

    record Message(String to, String subject, String plainText, String html) {}

    private final ObjectProvider<JavaMailSender> smtp;
    private final RestClient http;
    private final String providerSetting;
    private final String from;
    private final String resendApiKey;
    private final String brevoApiKey;
    private final String resendUrl;
    private final String brevoUrl;

    @Autowired
    MailDelivery(ObjectProvider<JavaMailSender> smtp,
                 ObjectProvider<RestClient.Builder> restClientBuilder,
                 @Value("${kaaj.mail.provider:smtp}") String provider,
                 @Value("${kaaj.mail.from:${spring.mail.username:}}") String from,
                 @Value("${kaaj.mail.resend-api-key:}") String resendApiKey,
                 @Value("${kaaj.mail.brevo-api-key:}") String brevoApiKey,
                 @Value("${kaaj.mail.resend-url:https://api.resend.com/emails}") String resendUrl,
                 @Value("${kaaj.mail.brevo-url:https://api.brevo.com/v3/smtp/email}") String brevoUrl) {
        this(smtp, buildClient(restClientBuilder.getIfAvailable(RestClient::builder)),
                provider, from, resendApiKey, brevoApiKey, resendUrl, brevoUrl);
    }

    MailDelivery(ObjectProvider<JavaMailSender> smtp, RestClient http, String provider, String from,
                 String resendApiKey, String brevoApiKey, String resendUrl, String brevoUrl) {
        this.smtp = smtp;
        this.http = http;
        this.providerSetting = provider == null ? "smtp" : provider.strip().toLowerCase(Locale.ROOT);
        this.from = from == null ? "" : from.strip();
        this.resendApiKey = resendApiKey == null ? "" : resendApiKey.strip();
        this.brevoApiKey = brevoApiKey == null ? "" : brevoApiKey.strip();
        this.resendUrl = resendUrl;
        this.brevoUrl = brevoUrl;
        resolveProvider();   // validate setting eagerly at startup
    }

    Provider resolveProvider() {
        return switch (providerSetting) {
            case "", "smtp" -> Provider.SMTP;
            case "resend" -> Provider.RESEND;
            case "brevo" -> Provider.BREVO;
            case "auto" -> {
                if (!resendApiKey.isBlank()) yield Provider.RESEND;
                if (!brevoApiKey.isBlank()) yield Provider.BREVO;
                yield Provider.SMTP;
            }
            default -> throw new IllegalStateException("Unsupported kaaj.mail.provider: " + providerSetting);
        };
    }

    void send(Message message) {
        if (from.isBlank()) throw new MailPreparationException("Configure the Kaaj mail sender");
        switch (resolveProvider()) {
            case SMTP -> sendSmtp(message);
            case RESEND -> sendResend(message);
            case BREVO -> sendBrevo(message);
        }
    }

    private void sendSmtp(Message message) {
        JavaMailSender sender = smtp.getObject();
        MimeMessage mime = sender.createMimeMessage();
        try {
            var headers = new MimeMessageHelper(mime, UTF8);
            headers.setFrom(extractAddress(from), "Kaaj");
            headers.setTo(message.to());
            headers.setSubject(message.subject());

            var plain = new MimeBodyPart();
            plain.setText(message.plainText(), UTF8);
            var html = new MimeBodyPart();
            html.setText(message.html(), UTF8, "html");
            var alternatives = new MimeMultipart("alternative");
            alternatives.addBodyPart(plain);
            alternatives.addBodyPart(html);
            mime.setContent(alternatives);
        } catch (MessagingException | UnsupportedEncodingException ex) {
            throw new MailPreparationException("Could not prepare email", ex);
        }
        sender.send(mime);
    }

    private void sendResend(Message message) {
        if (resendApiKey.isBlank()) throw new MailPreparationException("Set RESEND_API_KEY for Resend mail delivery");
        Map<String, Object> body = Map.of(
                "from", formatFrom(from),
                "to", List.of(message.to()),
                "subject", message.subject(),
                "text", message.plainText(),
                "html", message.html());
        try {
            http.post()
                    .uri(resendUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + resendApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new MailSendException("Resend email delivery failed", ex);
        }
    }

    private void sendBrevo(Message message) {
        if (brevoApiKey.isBlank()) throw new MailPreparationException("Set BREVO_API_KEY for Brevo mail delivery");
        Map<String, Object> body = Map.of(
                "sender", Map.of("name", "Kaaj", "email", extractAddress(from)),
                "to", List.of(Map.of("email", message.to())),
                "subject", message.subject(),
                "textContent", message.plainText(),
                "htmlContent", message.html());
        try {
            http.post()
                    .uri(brevoUrl)
                    .header("api-key", brevoApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new MailSendException("Brevo email delivery failed", ex);
        }
    }

    static String formatFrom(String raw) {
        return raw.contains("<") ? raw : "Kaaj <" + raw + ">";
    }

    static String extractAddress(String raw) {
        int start = raw.indexOf('<');
        int end = raw.indexOf('>', start + 1);
        if (start >= 0 && end > start) return raw.substring(start + 1, end).strip();
        return raw;
    }

    private static RestClient buildClient(RestClient.Builder builder) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return builder.requestFactory(factory).build();
    }
}
