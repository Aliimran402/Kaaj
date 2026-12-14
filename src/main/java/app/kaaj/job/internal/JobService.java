package app.kaaj.job.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.job.JobContent;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobModeration;
import app.kaaj.job.JobPublished;
import app.kaaj.job.JobRuleChecks;
import app.kaaj.job.JobStatus;
import app.kaaj.job.JobSubmitted;
import app.kaaj.job.JobSummary;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.DocumentCode;
import app.kaaj.shared.Taxonomy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: posting and managing jobs, the public {@link JobDirectory}, and {@link JobModeration} for scam screening
 * (M3-6). Every method that changes a post for an employer takes the signed-in user's ID and finds the post through the
 * business profile that user owns, so an employer can never see or change another employer's posts: they get 404, as
 * if the post didn't exist.
 */
@Service
@Transactional
class JobService implements JobDirectory, JobModeration {

    private static final Logger log = LoggerFactory.getLogger(JobService.class);

    /** The actions on "My jobs" besides editing (PUT) and deleting a draft (DELETE). */
    enum Action { SUBMIT, PAUSE, RESUME, CLOSE, REPOST }

    private final JobRepository jobs;
    private final EmployerDirectory employers;
    private final Taxonomy taxonomy;
    private final ApplicationEventPublisher events;
    private final int expiryDays;
    private final int maxOpenDays;
    private final boolean autoPublish;

    JobService(JobRepository jobs, EmployerDirectory employers, Taxonomy taxonomy, ApplicationEventPublisher events,
               @Value("${kaaj.jobs.expiry-days:30}") int expiryDays,
               @Value("${kaaj.jobs.max-open-days:90}") int maxOpenDays,
               @Value("${kaaj.jobs.auto-publish:false}") boolean autoPublish) {
        this.jobs = jobs;
        this.employers = employers;
        this.taxonomy = taxonomy;
        this.events = events;
        this.expiryDays = expiryDays;
        this.maxOpenDays = maxOpenDays;
        this.autoPublish = autoPublish;
    }

    // ---------------------------------------------------------------- the employer's own posts

    /** The signed-in employer's business profile (M1-3). Posting needs one: 409 until it is saved. */
    @Transactional(readOnly = true)
    EmployerSummary employerOf(UUID ownerUserId) {
        return employers.findByOwner(ownerUserId).orElseThrow(() -> ApiException.conflict("job.employer-profile-missing"));
    }

    @Transactional(readOnly = true)
    Job get(UUID ownerUserId, UUID jobId) {
        return jobs.findByIdAndEmployerId(jobId, employerOf(ownerUserId).id())
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
    }

    /**
     * Saves a new post as a draft, and submits it when {@code submit} is true: it goes live if the employer is
     * verified, and otherwise waits as a draft until they are. With an {@code Idempotency-Key}, sending the same request
     * twice (a double tap, a retry on a bad connection) creates one post: the second answer is the first post.
     */
    Job create(UUID ownerUserId, Job.Details details, boolean submit, UUID idempotencyKey) {
        EmployerSummary employer = employerOf(ownerUserId);
        if (idempotencyKey != null) {
            Optional<Job> earlier = jobs.findByIdempotencyKey(idempotencyKey);
            if (earlier.isPresent()) {
                if (!earlier.get().getEmployerId().equals(employer.id())) throw ApiException.conflict("job.idempotency-key-used");
                return earlier.get();
            }
        }
        check(details, submit);
        Instant now = now();
        checkDeadline(null, details.deadline(), now);
        Job job = jobs.save(Job.draft(employer.id(), details, idempotencyKey, now));
        if (submit) submit(job, employer, now);
        return job;
    }

    /**
     * Saves new content. A draft stays a draft unless {@code submit} is true. A published or paused post keeps its
     * status, so it must stay complete; it closes on its (maybe new) closing date.
     */
    Job update(UUID ownerUserId, UUID jobId, Job.Details details, boolean submit) {
        EmployerSummary employer = employerOf(ownerUserId);
        Job job = lockOwn(employer, jobId);
        Instant now = now();
        if (job.getStatus() == JobStatus.DRAFT) {
            check(details, submit);
            // A draft keeps an old date until it is published; a new date must be a possible one.
            if (!Objects.equals(details.deadline(), job.getDeadline())) checkDeadline(job, details.deadline(), now);
            job.edit(details, now, expiryDays);
            if (submit) submit(job, employer, now);
            return job;
        }
        if (job.getStatus() != JobStatus.PUBLISHED && job.getStatus() != JobStatus.PAUSED) {
            throw ApiException.conflict("job.not-editable");
        }
        check(details, true);
        checkDeadline(job, details.deadline(), now);
        job.edit(details, now, expiryDays);
        screenAgain(job, employer, now);
        return job;
    }

    /** Submit, pause, resume, close or repost. A repost answers with the new draft. */
    Job act(UUID ownerUserId, UUID jobId, Action action) {
        EmployerSummary employer = employerOf(ownerUserId);
        Job job = lockOwn(employer, jobId);
        Instant now = now();
        switch (action) {
            case SUBMIT -> {
                if (job.getStatus() != JobStatus.DRAFT) throw ApiException.conflict("job.not-a-draft");
                submit(job, employer, now);
            }
            case PAUSE -> job.pause(now);
            case RESUME -> job.resume(now);
            case CLOSE -> job.close(Job.CLOSED_BY_EMPLOYER, now);
            case REPOST -> {
                return jobs.save(job.repost(now));
            }
        }
        return job;
    }

    /**
     * Sets, changes or removes (null) the closing date of a draft, live or paused post. A live post then closes at the
     * end of that day, or without a date 30 days after it was first published.
     */
    Job changeDeadline(UUID ownerUserId, UUID jobId, LocalDate deadline) {
        Job job = lockOwn(employerOf(ownerUserId), jobId);
        if (!job.isEditable()) throw ApiException.conflict("job.not-editable");
        Instant now = now();
        checkDeadline(job, deadline, now);
        job.changeDeadline(deadline, now, expiryDays);
        return job;
    }

    /** Only drafts can be deleted; a post that was ever submitted is closed instead, so its history stays. */
    void deleteDraft(UUID ownerUserId, UUID jobId) {
        Job job = lockOwn(employerOf(ownerUserId), jobId);
        if (job.getStatus() != JobStatus.DRAFT) throw ApiException.conflict("job.delete-only-drafts");
        jobs.delete(job);
    }

    /**
     * The employer's account is being deleted ({@link app.kaaj.identity.AccountDeleted}): every post goes, with the
     * applications and saved jobs on them. Returns how many posts were deleted.
     */
    int deleteAllOf(UUID ownerUserId) {
        return employers.findByOwner(ownerUserId).map(employer -> jobs.deleteAllByEmployerId(employer.id())).orElse(0);
    }

    /**
     * An admin suspended the employer ({@link app.kaaj.identity.AccountSuspended}): every live or paused post goes
     * offline (BLOCKED, reason {@code EMPLOYER_SUSPENDED}), out of search, "Jobs for you" and applying, in the same
     * transaction. Posts in review keep waiting for their own decision. Returns how many posts went offline.
     */
    int suspendAllOf(UUID ownerUserId) {
        Instant now = now();
        return employers.findByOwner(ownerUserId).map(employer -> (int) jobs
                .lockByEmployer(employer.id(), EnumSet.of(JobStatus.PUBLISHED, JobStatus.PAUSED)).stream()
                .filter(job -> job.suspendWithEmployer(now))
                .count()).orElse(0);
    }

    /**
     * An admin reactivated the employer ({@link app.kaaj.identity.AccountReactivated}): the posts the suspension took
     * offline come back PAUSED, for the employer to resume (or close, if their time ran out). Returns how many.
     */
    int reactivateAllOf(UUID ownerUserId) {
        Instant now = now();
        return employers.findByOwner(ownerUserId).map(employer -> (int) jobs
                .lockByEmployer(employer.id(), EnumSet.of(JobStatus.BLOCKED)).stream()
                .filter(job -> job.reactivateWithEmployer(now))
                .count()).orElse(0);
    }

    /** "My jobs": newest first, optionally one status and a search in the titles (both languages). */
    @Transactional(readOnly = true)
    CursorPage<Job> list(UUID ownerUserId, JobStatus status, String query, String cursor, int size) {
        EmployerSummary employer = employerOf(ownerUserId);
        Set<JobStatus> statuses = status == null ? EnumSet.allOf(JobStatus.class) : EnumSet.of(status);
        String cleaned = query == null ? "" : query.strip().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "");
        String pattern = "%" + cleaned + "%";
        int pageSize = Math.clamp(size, 1, 50);
        PageRequest page = PageRequest.of(0, pageSize + 1);   // one more than asked: is there a next page?
        List<Job> rows;
        if (cursor == null || cursor.isBlank()) {
            rows = jobs.listFirstPage(employer.id(), statuses, pattern, page);
        } else {
            Cursor after = Cursor.decode(cursor);
            rows = jobs.listAfter(employer.id(), statuses, pattern, after.at(), after.id(), page);
        }
        if (rows.size() <= pageSize) return new CursorPage<>(rows, null);
        List<Job> items = List.copyOf(rows.subList(0, pageSize));
        Job last = items.getLast();
        return new CursorPage<>(items, new Cursor(last.getCreatedAt(), last.getId()).encode());
    }

    /** Posts per status, for the tabs on "My jobs". Statuses without posts count 0. */
    @Transactional(readOnly = true)
    Map<JobStatus, Long> counts(UUID ownerUserId) {
        EmployerSummary employer = employerOf(ownerUserId);
        Map<JobStatus, Long> counts = new EnumMap<>(JobStatus.class);
        for (JobStatus status : JobStatus.values()) counts.put(status, 0L);
        for (Object[] row : jobs.countByStatus(employer.id())) counts.put((JobStatus) row[0], (Long) row[1]);
        return counts;
    }

    /**
     * A post for the public job page with its state ({@link Job#publicState}): live, paused, or closed (closed or its
     * time over). 404 for a post that was never public, is held for review or was blocked.
     */
    @Transactional(readOnly = true)
    PublicPost getPublic(UUID jobId) {
        Instant now = now();
        return jobs.findById(jobId)
                .flatMap(job -> Optional.ofNullable(job.publicState(now)).map(state -> new PublicPost(job, state)))
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
    }

    /** A post and how the public page shows it. */
    record PublicPost(Job job, Job.PublicState state) {}

    @Transactional(readOnly = true)
    Optional<EmployerSummary> employer(UUID employerId) {
        return employers.findById(employerId);
    }

    // ---------------------------------------------------------------- events and scheduled work

    /** An admin approved the employer: their drafts that were waiting for it are submitted now. */
    int submitWaitingDrafts(UUID employerId) {
        EmployerSummary employer = employers.findById(employerId).orElse(null);
        if (employer == null || !employer.verified()) return 0;
        Instant now = now();
        int submitted = 0;
        LocalDate today = LocalDate.ofInstant(now, Job.BANGLADESH);
        for (Job job : jobs.lockWaiting(employerId, JobStatus.DRAFT, Job.AWAITING_VERIFICATION)) {
            // Its closing date passed while it waited: it becomes an ordinary draft, for the employer to pick a new date.
            if (job.getDeadline() != null && job.getDeadline().isBefore(today)) {
                job.stopWaiting(now);
                continue;
            }
            // A draft that is no longer complete (it can't be edited into that state, but just in case) stays a draft.
            if (JobRules.checkSubmit(job.details()).isEmpty()) {
                submit(job, employer, now);
                submitted++;
            }
        }
        return submitted;
    }

    /** Closes published and paused posts whose closing date (or 30 days) is over. */
    int closeExpired(Instant now) {
        List<Job> expired = jobs.lockExpired(List.of(JobStatus.PUBLISHED, JobStatus.PAUSED), now);
        expired.forEach(job -> job.close(Job.EXPIRED, now));
        if (!expired.isEmpty()) log.info("Closed {} job post(s) whose time was over", expired.size());
        return expired.size();
    }

    // ---------------------------------------------------------------- JobModeration (scam screening, M3-6)

    @Override
    @Transactional(readOnly = true)
    public Optional<JobContent> content(UUID jobId) {
        return jobs.findById(jobId).map(JobService::contentOf);
    }

    @Override
    public void publish(UUID jobId) {
        jobs.lockById(jobId).filter(job -> job.getStatus() == JobStatus.IN_REVIEW).ifPresent(job -> publishNow(job, now()));
    }

    @Override
    public void hold(UUID jobId, String reason) {
        jobs.lockById(jobId).ifPresent(job -> job.hold(reason, now()));
    }

    @Override
    public void block(UUID jobId, String reason) {
        jobs.lockById(jobId).ifPresent(job -> job.block(reason, now()));
    }

    @Override
    public void restore(UUID jobId) {
        jobs.lockById(jobId).filter(job -> job.getStatus() == JobStatus.BLOCKED).ifPresent(job -> publishNow(job, now()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> waitingForScreening(Instant before, int limit) {
        return jobs.findWaiting(JobStatus.IN_REVIEW, JobModeration.SCREENING, before, PageRequest.of(0, limit));
    }

    // ---------------------------------------------------------------- JobDirectory (for other modules)

    @Override
    @Transactional(readOnly = true)
    public Optional<JobSummary> findById(UUID jobId) {
        return jobs.findById(jobId).map(job -> summary(job, employers.findById(job.getEmployerId()).orElse(null)));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, JobSummary> findAllById(Collection<UUID> jobIds) {
        List<Job> found = jobs.findAllById(jobIds);
        Map<UUID, EmployerSummary> owners = employers.findAllById(found.stream().map(Job::getEmployerId).distinct().toList());
        Map<UUID, JobSummary> result = new LinkedHashMap<>();
        for (Job job : found) result.put(job.getId(), summary(job, owners.get(job.getEmployerId())));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> idsOfEmployer(UUID employerId) {
        return jobs.findIdsByEmployerId(employerId);
    }

    private static JobSummary summary(Job job, EmployerSummary employer) {
        return new JobSummary(job.getId(), job.getEmployerId(), employer == null ? null : employer.name(),
                employer != null && employer.verified(), job.getTitleBn(), job.getTitleEn(), job.getOccupationCode(),
                job.getJobType(), job.getShift(), job.getHours(), job.getOpenings(), job.getWageMin(), job.getWageMax(),
                job.getWagePeriod(), job.getWageMonthlyMax(), job.getAreaName(), job.isRemote(), job.getLatitude(),
                job.getLongitude(), job.getMinExperienceYears(), job.getSkills(), job.getRequiredDocuments(),
                job.getStatus(), job.getPublishedAt(), job.getExpiresAt(), job.getDeadline());
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Submits a complete post. An employer who isn't verified yet keeps it as a draft "waiting for verification".
     * Otherwise it goes to review and {@link JobSubmitted} lets scam screening (M3-6) publish, hold or block it; the
     * rules decide during this call, so the answer already shows the outcome unless the AI check still runs. With
     * {@code kaaj.jobs.auto-publish=true} (only without the trust module) it is published at once instead.
     */
    private void submit(Job job, EmployerSummary employer, Instant now) {
        check(job.details(), true);
        checkDeadline(job, job.getDeadline(), now);
        if (!employer.verified()) {
            job.awaitVerification(now);
            return;
        }
        job.submit(now);
        events.publishEvent(new JobSubmitted(job.getId(), employer.id()));
        if (autoPublish && job.getStatus() == JobStatus.IN_REVIEW) publishNow(job, now);
    }

    /**
     * An edit of a live or paused post is checked by the same rules as a new one (M3-5 and M3-6). When a rule flags the
     * new text, the post goes back to review and screening decides again; a clean edit stays live without asking the AI
     * (to save the free quota).
     */
    private void screenAgain(Job job, EmployerSummary employer, Instant now) {
        if (autoPublish || !JobRuleChecks.flags(JobRuleChecks.check(contentOf(job)))) return;
        job.hold(JobModeration.SCREENING, now);
        events.publishEvent(new JobSubmitted(job.getId(), employer.id()));
    }

    /** Publishes a post in review (or closes it if its time is over) and tells the other modules. */
    private void publishNow(Job job, Instant now) {
        job.publish(now, expiryDays);
        if (job.getStatus() == JobStatus.PUBLISHED) {
            events.publishEvent(new JobPublished(job.getId(), job.getEmployerId(), job.getPublishedAt(), job.getExpiresAt()));
        }
    }

    private static JobContent contentOf(Job job) {
        return new JobContent(job.getId(), job.getEmployerId(), job.getTitleBn(), job.getTitleEn(),
                job.getDescriptionBn(), job.getDescriptionEn(), job.getWageMin(), job.getWageMax(), job.getWagePeriod(),
                job.getHours(), job.getOpenings(), job.getAreaName(), job.getStatus(), job.getStatusReason(),
                job.getPublishedAt(), job.getUpdatedAt());
    }

    private Job lockOwn(EmployerSummary employer, UUID jobId) {
        return jobs.lockOwn(jobId, employer.id()).orElseThrow(() -> ApiException.notFound("job.not-found"));
    }

    /** 400 with the first problem: the posting rules, then the category and certificate trades in the Taxonomy. */
    private void check(Job.Details details, boolean submit) {
        Optional<String> problem = submit ? JobRules.checkSubmit(details) : JobRules.checkDraft(details);
        problem.ifPresent(code -> { throw ApiException.badRequest(code); });
        String occupation = Job.clean(details.occupationCode());
        if (occupation != null && taxonomy.occupation(occupation).isEmpty()) {
            throw ApiException.badRequest("job.category.unknown", occupation);
        }
        for (String code : details.requiredDocuments()) {
            Optional<String> trade = DocumentCode.parse(code).map(DocumentCode::trade);
            if (trade.isPresent() && taxonomy.occupation(trade.get()).isEmpty()) {
                throw ApiException.badRequest("job.document.unknown");
            }
        }
    }

    /**
     * 400 for a closing date that has passed or is too far away (JobRules.checkDeadline), and for removing the date
     * from a live post that is already older than 30 days (it would close at once).
     */
    private void checkDeadline(Job job, LocalDate deadline, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, Job.BANGLADESH);
        Instant publishedAt = job == null ? null : job.getPublishedAt();
        LocalDate firstDay = publishedAt == null ? today : LocalDate.ofInstant(publishedAt, Job.BANGLADESH);
        JobRules.checkDeadline(deadline, today, firstDay, maxOpenDays)
                .ifPresent(code -> { throw ApiException.badRequest(code, maxOpenDays); });
        if (deadline == null && publishedAt != null && !Job.expiryOf(publishedAt, null, expiryDays).isAfter(now)) {
            throw ApiException.badRequest("job.deadline.needed", expiryDays);
        }
    }

    /** Microseconds, like PostgreSQL's timestamptz, so a time read back from the database is the same instant. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
