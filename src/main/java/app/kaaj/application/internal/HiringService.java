package app.kaaj.application.internal;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationSummary;
import app.kaaj.application.Hiring;
import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.job.JobDirectory;
import app.kaaj.shared.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Model: the {@link Hiring} API, read only, with the same ownership rule as {@link ApplicantService}. */
@Service
@Transactional(readOnly = true)
class HiringService implements Hiring {
    private final JobApplicationRepository applications;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;

    HiringService(JobApplicationRepository applications, JobDirectory jobs, EmployerDirectory employers) {
        this.applications = applications;
        this.jobs = jobs;
        this.employers = employers;
    }

    @Override
    public List<ApplicationSummary> applicationsForJob(UUID employerUserId, UUID jobId) {
        UUID employerId = employerIdOf(employerUserId, "job.not-found");
        jobs.findById(jobId).filter(job -> job.employerId().equals(employerId))
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
        return applications.summariesForJob(jobId);
    }

    @Override
    public ApplicationSummary applicationForEmployer(UUID employerUserId, UUID applicationId) {
        UUID employerId = employerIdOf(employerUserId, "application.not-found");
        ApplicationSummary found = applications.summaryById(applicationId)
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        jobs.findById(found.jobId()).filter(job -> job.employerId().equals(employerId))
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        return found;
    }

    @Override
    public ApplicationSummary applicationForSeeker(UUID seekerUserId, UUID applicationId) {
        return applications.summaryById(applicationId).filter(found -> found.seekerUserId().equals(seekerUserId))
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
    }

    @Override
    public Set<UUID> jobsAppliedTo(UUID seekerUserId) {
        return new HashSet<>(applications.jobIdsOfSeeker(seekerUserId));
    }

    private UUID employerIdOf(UUID employerUserId, String notFound) {
        return employers.findByOwner(employerUserId).map(EmployerSummary::id)
                .orElseThrow(() -> ApiException.notFound(notFound));
    }
}
