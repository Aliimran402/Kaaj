package app.kaaj.job.internal;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * When an admin deletes an employer's account, their posts go first, in the same transaction: the employer module
 * ({@code @Order(2)}) then deletes the business profile these posts point to.
 */
@Component
class AccountDeletedJobsListener {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletedJobsListener.class);

    private final JobService jobs;

    AccountDeletedJobsListener(JobService jobs) {
        this.jobs = jobs;
    }

    @EventListener
    @Order(1)
    void on(AccountDeleted event) {
        if (event.role() != Role.EMPLOYER) return;
        int deleted = jobs.deleteAllOf(event.userId());
        log.info("Account {} deleted: removed {} job post(s)", event.userId(), deleted);
    }
}
