package app.kaaj.job.internal;

import app.kaaj.identity.AccountReactivated;
import app.kaaj.identity.AccountSuspended;
import app.kaaj.identity.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * When an admin suspends an employer (from the users page, or with "Suspend employer" in the moderation queue), all their
 * live and paused posts go offline at once, not only the reported one; reactivating the employer gives those posts back,
 * paused. A plain synchronous listener, so it happens in the suspension's own transaction.
 */
@Component
class AccountStatusJobsListener {

    private static final Logger log = LoggerFactory.getLogger(AccountStatusJobsListener.class);

    private final JobService jobs;

    AccountStatusJobsListener(JobService jobs) {
        this.jobs = jobs;
    }

    @EventListener
    void on(AccountSuspended event) {
        if (event.role() != Role.EMPLOYER) return;
        int offline = jobs.suspendAllOf(event.userId());
        log.info("Employer account {} suspended: took {} post(s) offline", event.userId(), offline);
    }

    @EventListener
    void on(AccountReactivated event) {
        if (event.role() != Role.EMPLOYER) return;
        int back = jobs.reactivateAllOf(event.userId());
        log.info("Employer account {} reactivated: {} post(s) back, paused", event.userId(), back);
    }
}
