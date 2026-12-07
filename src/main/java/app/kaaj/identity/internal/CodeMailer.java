package app.kaaj.identity.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class CodeMailer {
    private static final Logger log = LoggerFactory.getLogger(CodeMailer.class);
    private final ObjectProvider<JavaMailSender> mail;
    private final VerificationEmail verificationEmail;
    private final boolean logOnly;
    private final String from;

    CodeMailer(ObjectProvider<JavaMailSender> mail, VerificationEmail verificationEmail,
               @Value("${kaaj.mail.log-only:false}") boolean logOnly,
               @Value("${spring.mail.username:}") String from) {
        this.mail = mail; this.logOnly = logOnly; this.from = from;
        this.verificationEmail = verificationEmail;
    }

    void sendCode(String to, String code) {
        if (logOnly) {
            log.info("[DEV EMAIL] code for {}: {}", to, code);
            return;
        }
        if (from.isBlank()) throw new MailPreparationException("Configure the Kaaj mail sender");
        verificationEmail.send(mail.getObject(), from, to, code);
    }
}
