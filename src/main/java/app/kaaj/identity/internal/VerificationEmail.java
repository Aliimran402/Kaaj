package app.kaaj.identity.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
final class VerificationEmail {
    private final String template;

    VerificationEmail(@Value("classpath:mail/verification.html") Resource template) throws IOException {
        this.template = template.getContentAsString(StandardCharsets.UTF_8);
    }

    MailDelivery.Message compose(String to, String code) {
        String plain = """
                আপনার Kaaj যাচাই কোড / Your Kaaj verification code: %s

                Kaaj-এ নিবন্ধন শেষ করতে এই কোডটি লিখুন। মেয়াদ ১০ মিনিট।
                Enter this code in Kaaj to finish signing up. It is valid for 10 minutes.

                আপনি নিবন্ধনের অনুরোধ না করলে এই ইমেইলটি উপেক্ষা করুন।
                If you didn’t request this code, you can ignore this email.
                """.formatted(code);
        String html = template.replace("{{code}}", code);
        return new MailDelivery.Message(to, "Kaaj email verification / ইমেইল যাচাই", plain, html);
    }
}
