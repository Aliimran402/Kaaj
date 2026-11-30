package app.kaaj.credential.internal;

import java.time.Instant;
import java.time.LocalDate;

import app.kaaj.credential.CredentialExpired;
import app.kaaj.credential.CredentialExpiring;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Model: the daily job, at 02:00 in Dhaka. A verified document gets one {@link CredentialExpiring} 30 days before its
 * last valid day (notifications, M3-4, turn it into a reminder) and becomes EXPIRED, with
 * {@link CredentialExpired}, the day after it. It also runs at startup, so a laptop that was off at 02:00 catches up;
 * the badges themselves never show an expired document, job or no job.
 * <p>
 * Public only so the flow tests can run a day by hand; other modules must not use it.
 */
@Component
public class ExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(ExpiryJob.class);

    public record Result(int reminded, int expired) {}

    private final SeekerDocumentRepository documents;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;

    ExpiryJob(SeekerDocumentRepository documents, ApplicationEventPublisher events,
              PlatformTransactionManager transactions) {
        this.documents = documents;
        this.events = events;
        this.transaction = new TransactionTemplate(transactions);
    }

    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Dhaka")
    void daily() {
        run(DocumentService.today());
    }

    @EventListener(ApplicationReadyEvent.class)
    void atStartup() {
        run(DocumentService.today());
    }

    /** One pass for {@code today}; safe to run more than once a day (each reminder and expiry happens once). */
    public Result run(LocalDate today) {
        Result result = transaction.execute(status -> {
            int reminded = 0;
            int expired = 0;
            Instant now = Instant.now();
            for (SeekerDocument document : documents.findVerifiedExpiringBy(today.plusDays(SeekerDocument.REMINDER_DAYS))) {
                if (document.expireIfPast(today, now)) {
                    expired++;
                    events.publishEvent(new CredentialExpired(document.getUserId(), document.getId(),
                            document.getCodes(), document.getExpiresOn()));
                } else if (document.remindIfDue(today, now)) {
                    reminded++;
                    events.publishEvent(new CredentialExpiring(document.getUserId(), document.getId(),
                            document.getCodes(), document.getExpiresOn()));
                }
            }
            return new Result(reminded, expired);
        });
        if (result != null && (result.reminded() > 0 || result.expired() > 0)) {
            log.info("Documents on {}: {} reminded, {} expired", today, result.reminded(), result.expired());
        }
        return result;
    }
}
