package app.kaaj.trust.internal;

import app.kaaj.employer.EmployerDirectory;
import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.Role;
import app.kaaj.job.JobDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * When an admin deletes an account ({@link AccountDeleted}), in the same transaction:
 * <ul>
 *   <li>an employer's: the cases about their posts go, open or decided, with the reports in them. A case about a post
 *       that no longer exists could never be decided, and would stay in the admin's queue. This runs before the job
 *       module removes the posts ({@code @Order(1)}), while they can still be found.</li>
 *   <li>anyone's: the reports they sent go, and the cases they were in count them no more.</li>
 * </ul>
 */
@Component
class AccountDeletedTrustListener {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletedTrustListener.class);

    private final CaseStore cases;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;

    AccountDeletedTrustListener(CaseStore cases, JobDirectory jobs, EmployerDirectory employers) {
        this.cases = cases;
        this.jobs = jobs;
        this.employers = employers;
    }

    @EventListener
    @Order(0)
    void on(AccountDeleted event) {
        if (event.role() == Role.EMPLOYER) {
            int removed = employers.findByOwner(event.userId())
                    .map(employer -> cases.deleteAbout(CaseStore.JOB, jobs.idsOfEmployer(employer.id())))
                    .orElse(0);
            if (removed > 0) log.info("Account {} deleted: removed {} moderation case(s) about its posts", event.userId(), removed);
        }
        cases.forgetReportsOf(event.userId());
    }
}
