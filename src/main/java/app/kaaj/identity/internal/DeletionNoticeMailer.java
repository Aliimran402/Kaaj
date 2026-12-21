package app.kaaj.identity.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

/**
 * Emails the person whose account an admin deleted: the admin's reason, and until when the email can't make a new
 * account. Bangla and English in one email, like the verification code (we don't know the person's language).
 * <p>
 * Sent after the deletion commits, on another thread: a mail problem never undoes or slows the deletion, and a deletion
 * that rolls back sends nothing. If sending fails the notice is lost (events are kept in memory only); the log says so.
 * With {@code kaaj.mail.log-only} (dev) the notice, reason included, goes to the log instead, as the codes do.
 */
@Component
class DeletionNoticeMailer {
    private static final Logger log = LoggerFactory.getLogger(DeletionNoticeMailer.class);
    private static final String UTF8 = StandardCharsets.UTF_8.name();
    private static final Locale BANGLA = Locale.forLanguageTag("bn-BD");

    private final MailDelivery delivery;
    private final String template;
    private final boolean logOnly;

    DeletionNoticeMailer(MailDelivery delivery,
                         @Value("classpath:mail/account-deleted.html") Resource template,
                         @Value("${kaaj.mail.log-only:false}") boolean logOnly) throws IOException {
        this.delivery = delivery;
        this.template = template.getContentAsString(StandardCharsets.UTF_8);
        this.logOnly = logOnly;
    }

    @Async
    @TransactionalEventListener
    void send(AccountDeletionNotice notice) {
        if (logOnly) {
            log.info("[DEV EMAIL] account deletion notice for {}: reason \"{}\"; blocked for {} until {}", notice.email(),
                    notice.reason(), duration(notice.blockedFor(), Locale.ENGLISH),
                    EmailBlocks.formatTime(notice.blockedUntil(), Locale.ENGLISH));
            return;
        }
        try {
            delivery.send(compose(notice));
        } catch (RuntimeException ex) {
            // Neither the address nor the reason goes to the log
            log.warn("Could not email the account deletion notice ({})", ex.getClass().getSimpleName());
        }
    }

    /** The email itself; the reason is escaped in the HTML part (an admin's text, never markup). */
    MailDelivery.Message compose(AccountDeletionNotice notice) {
        String forEn = duration(notice.blockedFor(), Locale.ENGLISH);
        String forBn = duration(notice.blockedFor(), BANGLA);
        String untilEn = EmailBlocks.formatTime(notice.blockedUntil(), Locale.ENGLISH);
        String untilBn = EmailBlocks.formatTime(notice.blockedUntil(), BANGLA);
        String plain = """
                একজন প্রশাসক আপনার Kaaj অ্যাকাউন্ট এবং এর সব তথ্য মুছে ফেলেছেন।
                An administrator deleted your Kaaj account and everything in it.

                কারণ / Reason:
                %s

                আগামী %s এই ইমেইল দিয়ে নতুন অ্যাকাউন্ট খোলা যাবে না (ইমেইল বা Google দিয়ে), %s (ঢাকার সময়) পর্যন্ত।
                This email can't be used to create a new account (with email or Google) for %s, until %s (Dhaka time).

                এটি একটি স্বয়ংক্রিয় বার্তা। / This is an automatic message.
                """.formatted(notice.reason(), forBn, untilBn, forEn, untilEn);
        String html = template
                .replace("{{reason}}", HtmlUtils.htmlEscape(notice.reason(), UTF8).replace("\n", "<br>"))
                .replace("{{forBn}}", forBn).replace("{{untilBn}}", untilBn)
                .replace("{{forEn}}", forEn).replace("{{untilEn}}", untilEn);
        return new MailDelivery.Message(
                notice.email(),
                "Your Kaaj account was deleted / আপনার Kaaj অ্যাকাউন্ট মুছে ফেলা হয়েছে",
                plain,
                html);
    }

    private static String duration(Duration length, Locale locale) {
        return EmailBlocks.duration(length, locale);
    }
}
