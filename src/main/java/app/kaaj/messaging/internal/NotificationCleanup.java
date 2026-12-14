package app.kaaj.messaging.internal;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes in-app notifications (M3-4) read long ago, every night ({@code kaaj.notifications.cleanup-cron}), so the
 * table doesn't grow for ever. Only read ones: an unread notification stays until it is read, however old.
 * {@code kaaj.notifications.keep-read-days} (90 by default) says how long a read one stays in the list.
 */
@Component
class NotificationCleanup {

    private static final Logger log = LoggerFactory.getLogger(NotificationCleanup.class);

    private final NotificationStore notifications;
    private final Duration keepRead;

    NotificationCleanup(NotificationStore notifications, @Value("${kaaj.notifications.keep-read-days:90}") int keepReadDays) {
        if (keepReadDays < 1) throw new IllegalArgumentException("kaaj.notifications.keep-read-days must be at least 1");
        this.notifications = notifications;
        this.keepRead = Duration.ofDays(keepReadDays);
    }

    @Scheduled(cron = "${kaaj.notifications.cleanup-cron:0 30 3 * * *}", zone = "Asia/Dhaka")
    @Transactional
    void deleteOldReadNotifications() {
        int deleted = notifications.deleteReadBefore(Instant.now().minus(keepRead));
        if (deleted > 0) log.info("Deleted {} notification(s) read more than {} days ago", deleted, keepRead.toDays());
    }
}
