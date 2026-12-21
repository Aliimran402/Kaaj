package app.kaaj.identity.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class CodeMailer {
    private static final Logger log = LoggerFactory.getLogger(CodeMailer.class);
    private final MailDelivery delivery;
    private final VerificationEmail verificationEmail;
    private final boolean logOnly;

    CodeMailer(MailDelivery delivery, VerificationEmail verificationEmail,
               @Value("${kaaj.mail.log-only:false}") boolean logOnly) {
        this.delivery = delivery;
        this.verificationEmail = verificationEmail;
        this.logOnly = logOnly;
    }

    void sendCode(String to, String code) {
        if (logOnly) {
            log.info("[DEV EMAIL] code for {}: {}", to, code);
            return;
        }
        delivery.send(verificationEmail.compose(to, code));
    }
}
