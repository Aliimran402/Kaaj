package app.kaaj.application.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationStatusChanged;
import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.CredentialBadges;
import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: the employer's side: who applied to their own posts, opening an application (marks it viewed) and deciding.
 * Another employer's post or application answers 404, as if it didn't exist.
 */
@Service
@Transactional
class ApplicantService {

    /**
     * An application with what the employer sees of the applicant. {@code profile} is null if the job seeker has no
     * profile any more; {@code phone} is only filled when the employer opened the application and it isn't withdrawn.
     */
    record Applicant(JobApplication application, JobSummary job, SeekerSummary profile, List<CredentialBadge> badges,
                     String phone) {}

    private final JobApplicationRepository applications;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;
    private final SeekerDirectory seekers;
    private final CredentialBadges badges;
    private final ApplicationEventPublisher events;

    ApplicantService(JobApplicationRepository applications, JobDirectory jobs, EmployerDirectory employers,
                     SeekerDirectory seekers, CredentialBadges badges, ApplicationEventPublisher events) {
        this.applications = applications;
        this.jobs = jobs;
        this.employers = employers;
        this.seekers = seekers;
        this.badges = badges;
        this.events = events;
    }

    /** A post's applicants, earliest first, 20 a page; {@code statuses} empty means all of them. */
    @Transactional(readOnly = true)
    CursorPage<Applicant> applicants(UUID employerUserId, UUID jobId, Set<ApplicationStatus> statuses, String cursor) {
        JobSummary job = ownJob(employerUserId, jobId);
        Set<ApplicationStatus> wanted = statuses == null || statuses.isEmpty()
                ? Set.of(ApplicationStatus.values()) : statuses;
        PageRequest page = PageRequest.of(0, ApplicationService.PAGE_SIZE + 1);
        List<JobApplication> found;
        if (cursor == null || cursor.isBlank()) {
            found = applications.jobFirstPage(jobId, wanted, page);
        } else {
            Cursor after = Cursor.decode(cursor);
            found = applications.jobAfter(jobId, wanted, after.at(), after.id(), page);
        }
        CursorPage<JobApplication> result = ApplicationService.pageOf(found, JobApplication::getAppliedAt);
        List<UUID> people = result.items().stream().map(JobApplication::getSeekerId).toList();
        Map<UUID, SeekerSummary> profiles = people.isEmpty() ? Map.of() : seekers.findAllByOwner(people);
        Map<UUID, List<CredentialBadge>> badgesOf = people.isEmpty() ? Map.of() : badges.ofAll(people);
        return result.map(application -> new Applicant(application, job, profiles.get(application.getSeekerId()),
                badgesOf.getOrDefault(application.getSeekerId(), List.of()), null));
    }

    /** How many of the post's applications are in each status (every status, zero included). */
    @Transactional(readOnly = true)
    Map<ApplicationStatus, Long> counts(UUID employerUserId, UUID jobId) {
        ownJob(employerUserId, jobId);
        return ApplicationService.countsOf(applications.countsForJob(jobId));
    }

    /** Opens one application: a new one becomes VIEWED, and the employer now sees the phone number. */
    Applicant open(UUID employerUserId, UUID applicationId) {
        Own own = ownApplication(employerUserId, applicationId);
        ApplicationStatus before = own.application().markViewed(Instant.now());
        if (before != null) publishChange(own, before);
        return detail(own);
    }

    /**
     * The employer's decision, with an optional note the job seeker sees. INTERVIEWED needs the interview's date, time
     * and place (M3-2); the other decisions take none ({@link JobApplication#decide}).
     */
    Applicant decide(UUID employerUserId, UUID applicationId, ApplicationStatus next, String note, Interview interview) {
        Own own = ownApplication(employerUserId, applicationId);
        ApplicationStatus before = own.application().getStatus();
        own.application().decide(next, note, interview, Instant.now());
        publishChange(own, before);
        return detail(own);
    }

    /** For "My jobs" (M3-2): how many people applied to a post, and how many of them the employer hasn't opened yet. */
    record JobCount(UUID jobId, long applicants, long unopened) {}

    /**
     * The applicant counts of each of the employer's posts that has applications; withdrawn applications aren't
     * counted. An employer without a business profile has none.
     */
    @Transactional(readOnly = true)
    List<JobCount> countsByJob(UUID employerUserId) {
        List<UUID> own = employers.findByOwner(employerUserId).map(e -> jobs.idsOfEmployer(e.id())).orElse(List.of());
        if (own.isEmpty()) return List.of();
        Map<UUID, long[]> totals = new java.util.LinkedHashMap<>();
        for (JobApplicationRepository.JobStatusCount row : applications.countsForJobs(own)) {
            if (row.getStatus() == ApplicationStatus.WITHDRAWN) continue;
            long[] counts = totals.computeIfAbsent(row.getJobId(), id -> new long[2]);
            counts[0] += row.getTotal();
            if (row.getStatus() == ApplicationStatus.APPLIED) counts[1] += row.getTotal();
        }
        return totals.entrySet().stream()
                .map(e -> new JobCount(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();
    }

    private record Own(JobApplication application, JobSummary job) {}

    private Own ownApplication(UUID employerUserId, UUID applicationId) {
        UUID employerId = employerIdOf(employerUserId);
        JobApplication application = applications.lockById(applicationId)
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        JobSummary job = jobs.findById(application.getJobId())
                .filter(found -> found.employerId().equals(employerId))
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        return new Own(application, job);
    }

    private Applicant detail(Own own) {
        UUID seekerId = own.application().getSeekerId();
        // The phone number only while the job seeker is applying: never after they withdrew (the M1-2 promise)
        String phone = own.application().getStatus() == ApplicationStatus.WITHDRAWN
                ? null : seekers.phoneOf(seekerId).orElse(null);
        return new Applicant(own.application(), own.job(), seekers.findByOwner(seekerId).orElse(null),
                badges.of(seekerId), phone);
    }

    private void publishChange(Own own, ApplicationStatus before) {
        JobApplication application = own.application();
        events.publishEvent(new ApplicationStatusChanged(application.getId(), application.getJobId(),
                own.job().employerId(), application.getSeekerId(), before, application.getStatus()));
    }

    private JobSummary ownJob(UUID employerUserId, UUID jobId) {
        UUID employerId = employerIdOf(employerUserId);
        return jobs.findById(jobId).filter(job -> job.employerId().equals(employerId))
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
    }

    private UUID employerIdOf(UUID employerUserId) {
        return employers.findByOwner(employerUserId).map(EmployerSummary::id)
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
    }
}
