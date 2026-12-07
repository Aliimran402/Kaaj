package app.kaaj.identity.internal;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

@Component
final class VerificationEmail {
    private static final String UTF8 = StandardCharsets.UTF_8.name();
    private final String template;

    VerificationEmail(@Value("classpath:mail/verification.html") Resource template) throws IOException {
        this.template = template.getContentAsString(StandardCharsets.UTF_8);
    }

    void send(JavaMailSender sender, String from, String to, String code) {
        var message = sender.createMimeMessage();
        try {
            var headers = new MimeMessageHelper(message, UTF8);
            headers.setFrom(from, "Kaaj");
            headers.setTo(to);
            headers.setSubject("Kaaj email verification / ইমেইল যাচাই");

            var plain = new MimeBodyPart();
            plain.setText("""
                    আপনার Kaaj যাচাই কোড / Your Kaaj verification code: %s

                    Kaaj-এ নিবন্ধন শেষ করতে এই কোডটি লিখুন। মেয়াদ ১০ মিনিট।
                    Enter this code in Kaaj to finish signing up. It is valid for 10 minutes.

                    আপনি নিবন্ধনের অনুরোধ না করলে এই ইমেইলটি উপেক্ষা করুন।
                    If you didn’t request this code, you can ignore this email.
                    """.formatted(code), UTF8);
            var html = new MimeBodyPart();
            html.setText(template.replace("{{code}}", code), UTF8, "html");
            var alternatives = new MimeMultipart("alternative");
            alternatives.addBodyPart(plain);
            alternatives.addBodyPart(html);
            message.setContent(alternatives);
        } catch (MessagingException | UnsupportedEncodingException ex) {
            throw new MailPreparationException("Could not prepare the verification email", ex);
        }
        sender.send(message);
    }
}
