package app.kaaj.job.internal;

import app.kaaj.employer.EmployerVerified;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * When an admin approves an employer (M1-3), the posts they tried to publish while they weren't verified are
 * submitted: after the admin's decision is saved, on another thread, in a transaction of their own.
 */
@Component
class EmployerVerifiedListener {

    private static final Logger log = LoggerFactory.getLogger(EmployerVerifiedListener.class);

    private final JobService jobs;

    EmployerVerifiedListener(JobService jobs) {
        this.jobs = jobs;
    }

    @ApplicationModuleListener
    void on(EmployerVerified event) {
        int submitted = jobs.submitWaitingDrafts(event.employerId());
        if (submitted > 0) log.info("Employer {} was verified: submitted {} waiting post(s)", event.employerId(), submitted);
    }
}
