package app.kaaj.application.internal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationStatusChanged;
import app.kaaj.application.ApplicationSubmitted;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Model: the job seeker's side: applying with the Kaaj profile, withdrawing, and "My applications". */
@Service
@Transactional
class ApplicationService {
    static final int PAGE_SIZE = 20;

    /** The tabs of "My applications". */
    enum Group {
        ALL(EnumSet.allOf(ApplicationStatus.class)),
        ACTIVE(ApplicationStatus.ACTIVE),
        HIRED(EnumSet.of(ApplicationStatus.HIRED)),
        NOT_SELECTED(EnumSet.of(ApplicationStatus.NOT_SELECTED)),
        WITHDRAWN(EnumSet.of(ApplicationStatus.WITHDRAWN));

        final Set<ApplicationStatus> statuses;

        Group(Set<ApplicationStatus> statuses) { this.statuses = statuses; }
    }

    /** The application, and whether this call made it (false: it already existed, or was applied to again). */
    record Applied(JobApplication application, JobSummary job, boolean created) {}

    /** A page of applications with their posts. */
    record Page(CursorPage<JobApplication> applications, Map<UUID, JobSummary> jobs) {}

    private final JobApplicationRepository applications;
    private final JobDirectory jobs;
    private final SeekerDirectory seekers;
    private final ApplicationEventPublisher events;
    private final int perDay;

    ApplicationService(JobApplicationRepository applications, JobDirectory jobs, SeekerDirectory seekers,
                       ApplicationEventPublisher events, @Value("${kaaj.applications.per-day:30}") int perDay) {
        this.applications = applications;
        this.jobs = jobs;
        this.seekers = seekers;
        this.events = events;
        this.perDay = perDay;
    }

    /**
     * One-click apply with the Kaaj profile. Applying again to a post already applied to changes nothing (a double
     * tap is safe); after withdrawing, it reopens the application while the post is open.
     */
    Applied apply(UUID seekerId, UUID jobId) {
        if (seekers.findByOwner(seekerId).isEmpty()) throw ApiException.conflict("application.profile.missing");
        // A post that never went live doesn't exist for job seekers
        JobSummary job = jobs.findById(jobId).filter(found -> found.publishedAt() != null)
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
        Instant now = Instant.now();
        Optional<JobApplication> existing = applications.lockBySeekerAndJob(seekerId, jobId);
        if (existing.isPresent() && existing.get().getStatus().active()) return new Applied(existing.get(), job, false);
        if (!job.openForApplications(now)) throw ApiException.conflict("application.job.closed");
        if (applications.countBySeekerIdAndAppliedAtAfter(seekerId, now.minus(1, ChronoUnit.DAYS)) >= perDay) {
            throw ApiException.tooMany("application.too-many", perDay);
        }
        JobApplication application;
        if (existing.isPresent()) {
            application = existing.get();
            application.applyAgain(now);   // refused after a decision (hired, not selected)
        } else {
            application = applications.save(JobApplication.apply(jobId, seekerId, now));
        }
        events.publishEvent(new ApplicationSubmitted(application.getId(), jobId, job.employerId(), seekerId));
        return new Applied(application, job, existing.isEmpty());
    }

    /** The job seeker withdraws their own application, until the employer has decided. */
    Applied withdraw(UUID seekerId, UUID applicationId) {
        JobApplication application = applications.lockById(applicationId)
                .filter(found -> found.getSeekerId().equals(seekerId))
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        ApplicationStatus before = application.getStatus();
        application.withdraw(Instant.now());
        JobSummary job = jobs.findById(application.getJobId()).orElse(null);
        events.publishEvent(new ApplicationStatusChanged(application.getId(), application.getJobId(),
                job == null ? null : job.employerId(), seekerId, before, ApplicationStatus.WITHDRAWN));
        return new Applied(application, job, false);
    }

    /** "My applications": the latest first, 20 a page. */
    @Transactional(readOnly = true)
    Page mine(UUID seekerId, Group group, String cursor) {
        PageRequest page = PageRequest.of(0, PAGE_SIZE + 1);
        List<JobApplication> found;
        if (cursor == null || cursor.isBlank()) {
            found = applications.seekerFirstPage(seekerId, group.statuses, page);
        } else {
            Cursor after = Cursor.decode(cursor);
            found = applications.seekerAfter(seekerId, group.statuses, after.at(), after.id(), page);
        }
        CursorPage<JobApplication> result = pageOf(found, JobApplication::getAppliedAt);
        return new Page(result, jobsOf(result.items()));
    }

    @Transactional(readOnly = true)
    Applied one(UUID seekerId, UUID applicationId) {
        JobApplication application = applications.findById(applicationId)
                .filter(found -> found.getSeekerId().equals(seekerId))
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        return new Applied(application, jobs.findById(application.getJobId()).orElse(null), false);
    }

    /** The job seeker's application to one post, if any: the job page shows "Applied" instead of the button. */
    @Transactional(readOnly = true)
    Optional<Applied> forJob(UUID seekerId, UUID jobId) {
        return applications.findBySeekerIdAndJobId(seekerId, jobId)
                .map(application -> new Applied(application, jobs.findById(jobId).orElse(null), false));
    }

    /** How many applications are in each status (every status, zero included). */
    @Transactional(readOnly = true)
    Map<ApplicationStatus, Long> counts(UUID seekerId) {
        return countsOf(applications.countsForSeeker(seekerId));
    }

    private Map<UUID, JobSummary> jobsOf(Collection<JobApplication> found) {
        if (found.isEmpty()) return Map.of();
        return jobs.findAllById(found.stream().map(JobApplication::getJobId).distinct().toList());
    }

    static Map<ApplicationStatus, Long> countsOf(List<JobApplicationRepository.StatusCount> rows) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) counts.put(status, 0L);
        for (JobApplicationRepository.StatusCount row : rows) counts.put(row.getStatus(), row.getTotal());
        return counts;
    }

    /** One more row than a page was read: if it is there, the page has a next cursor. */
    static CursorPage<JobApplication> pageOf(List<JobApplication> found,
                                             Function<JobApplication, Instant> time) {
        if (found.size() <= PAGE_SIZE) return new CursorPage<>(found, null);
        List<JobApplication> items = new ArrayList<>(found.subList(0, PAGE_SIZE));
        JobApplication last = items.getLast();
        return new CursorPage<>(items, new Cursor(time.apply(last), last.getId()).encode());
    }
}
