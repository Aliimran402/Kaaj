package app.kaaj.job.internal;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import app.kaaj.job.JobModeration;
import app.kaaj.job.JobStatus;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.UuidV7;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Model: a job post (table {@code job}, migration V230). Every status change goes through this class, so the rules in
 * {@link JobStatus} always hold; {@link JobRules} checks the content before it gets here.
 */
@Entity
@Table(name = "job")
class Job implements Persistable<UUID> {

    /** A complete post whose employer isn't verified yet: it waits as a DRAFT and is submitted once they are. */
    static final String AWAITING_VERIFICATION = "AWAITING_VERIFICATION";
    /** Closed by the hourly job: its closing date, or the 30 days without one, is over. */
    static final String EXPIRED = "EXPIRED";
    static final String CLOSED_BY_EMPLOYER = "CLOSED_BY_EMPLOYER";

    /** Closing dates are days in Bangladesh: a post with the date 15 January is open until the end of that day there. */
    static final ZoneId BANGLADESH = ZoneId.of("Asia/Dhaka");

    /** The post as the employer fills in the "Post a job" form. */
    record Details(
            String titleBn, String titleEn, String descriptionBn, String descriptionEn, String occupationCode,
            JobType jobType, WorkShift shift, String hours, Integer openings,
            Integer wageMin, Integer wageMax, WagePeriod wagePeriod,
            Double latitude, Double longitude, String areaName, boolean remote,
            Integer minExperienceYears, List<String> skills, List<String> requiredDocuments,
            LocalDate deadline) {

        Details {
            skills = skills == null ? List.of() : skills;
            requiredDocuments = requiredDocuments == null ? List.of() : requiredDocuments;
        }
    }

    @Id private UUID id;
    private UUID employerId;
    private String occupationCode;
    private String titleBn;
    private String titleEn;
    private String descriptionBn;
    private String descriptionEn;
    @Enumerated(EnumType.STRING) private JobType jobType;
    @Enumerated(EnumType.STRING) private WorkShift shift;
    private String hours;
    private int openings;
    private Integer wageMin;
    private Integer wageMax;
    @Enumerated(EnumType.STRING) private WagePeriod wagePeriod;
    private Integer wageMonthlyMax;
    private Double latitude;
    private Double longitude;
    private String areaName;
    private boolean remote;
    private Integer minExperienceYears;
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] skills = {};
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] requiredDocuments = {};
    /** The last day people can apply (Bangladesh time), or null for 30 days after the first publication. */
    private LocalDate deadline;
    @Enumerated(EnumType.STRING) private JobStatus status;
    private String statusReason;
    private Instant publishedAt;
    private Instant expiresAt;
    private Instant closedAt;
    private UUID repostedFrom;
    private UUID idempotencyKey;
    private Instant createdAt;
    private Instant updatedAt;

    @Transient private boolean isNew = true;

    protected Job() {}

    static Job draft(UUID employerId, Details details, UUID idempotencyKey, Instant now) {
        Job job = new Job();
        job.id = UuidV7.next();
        job.employerId = employerId;
        job.status = JobStatus.DRAFT;
        job.idempotencyKey = idempotencyKey;
        job.createdAt = now;
        job.apply(details, now);
        return job;
    }

    /**
     * New content. Drafts, published and paused posts can be edited; the status stays as it is. A live post closes on
     * its (maybe new) closing date. A draft that was waiting for verification stops waiting: it waits again when the
     * employer publishes it again.
     */
    void edit(Details details, Instant now, int expiryDays) {
        requireEditable();
        apply(details, now);
        if (status == JobStatus.DRAFT) statusReason = null;
        if (publishedAt != null) expiresAt = expiryOf(publishedAt, deadline, expiryDays);
    }

    /** Sets, changes or removes (null) the closing date, from "My jobs" without the whole form. */
    void changeDeadline(LocalDate newDeadline, Instant now, int expiryDays) {
        requireEditable();
        deadline = newDeadline;
        if (publishedAt != null) expiresAt = expiryOf(publishedAt, deadline, expiryDays);
        updatedAt = now;
    }

    /** Drafts, published and paused posts can be changed; closed, blocked and posts in review can't. */
    boolean isEditable() {
        return status == JobStatus.DRAFT || status == JobStatus.PUBLISHED || status == JobStatus.PAUSED;
    }

    /** A draft whose employer was verified too late (its closing date had passed): it stays an ordinary draft. */
    void stopWaiting(Instant now) {
        if (!isAwaitingVerification()) return;
        statusReason = null;
        updatedAt = now;
    }

    void submit(Instant now) {
        moveTo(JobStatus.IN_REVIEW, now);
        statusReason = null;
    }

    /** The post is complete, but its employer isn't verified yet: it stays a draft until they are. */
    void awaitVerification(Instant now) {
        if (status != JobStatus.DRAFT) throw ApiException.conflict("job.not-a-draft");
        statusReason = AWAITING_VERIFICATION;
        updatedAt = now;
    }

    /**
     * Publishes a post in review. It closes at the end of its closing date, or without one 30 days after the first
     * publication (kept when the same post is published again later). A post whose time is already over is closed.
     */
    void publish(Instant now, int expiryDays) {
        if (!status.canMoveTo(JobStatus.PUBLISHED)) throw ApiException.conflict("job.status.invalid-move");
        Instant expiry = expiryOf(publishedAt != null ? publishedAt : now, deadline, expiryDays);
        if (!expiry.isAfter(now)) {
            close(EXPIRED, now);
            return;
        }
        if (publishedAt == null) publishedAt = now;
        expiresAt = expiry;
        moveTo(JobStatus.PUBLISHED, now);
        statusReason = null;
    }

    /**
     * Scam screening (M3-6) keeps the post out of search until a decision: a post in review stays there with the new
     * reason; a published or paused post goes back to review. False, and nothing changes, for any other status.
     */
    boolean hold(String reason, Instant now) {
        if (status == JobStatus.IN_REVIEW) {
            statusReason = reason;
            updatedAt = now;
            return true;
        }
        if (status != JobStatus.PUBLISHED && status != JobStatus.PAUSED) return false;
        moveTo(JobStatus.IN_REVIEW, now);
        statusReason = reason;
        return true;
    }

    /** Screening or a moderator blocks a post in review, live or paused. False, and nothing changes, otherwise. */
    boolean block(String reason, Instant now) {
        if (status != JobStatus.IN_REVIEW && status != JobStatus.PUBLISHED && status != JobStatus.PAUSED) return false;
        moveTo(JobStatus.BLOCKED, now);
        statusReason = reason;
        return true;
    }

    void pause(Instant now) {
        requireStatus(JobStatus.PUBLISHED);
        moveTo(JobStatus.PAUSED, now);
    }

    /**
     * The employer was suspended: a live or paused post goes offline (BLOCKED, reason {@code EMPLOYER_SUSPENDED}). False,
     * and nothing changes, for any other status: drafts and closed posts aren't public, and a post in review or already
     * blocked keeps its own reason and decision.
     */
    boolean suspendWithEmployer(Instant now) {
        if (status != JobStatus.PUBLISHED && status != JobStatus.PAUSED) return false;
        moveTo(JobStatus.BLOCKED, now);
        statusReason = JobModeration.EMPLOYER_SUSPENDED;
        return true;
    }

    /**
     * The employer was reactivated: a post the suspension took offline comes back PAUSED, for the employer to resume, or
     * closes if its time ran out meanwhile. False, and nothing changes, for any other post (one an admin removed stays
     * removed).
     */
    boolean reactivateWithEmployer(Instant now) {
        if (status != JobStatus.BLOCKED || !JobModeration.EMPLOYER_SUSPENDED.equals(statusReason)) return false;
        if (isExpired(now)) {
            close(EXPIRED, now);
            return true;
        }
        moveTo(JobStatus.PAUSED, now);
        statusReason = null;
        return true;
    }

    /** Puts a paused post back online, or closes it if its time is already over. */
    void resume(Instant now) {
        requireStatus(JobStatus.PAUSED);
        if (isExpired(now)) {
            close(EXPIRED, now);
            return;
        }
        moveTo(JobStatus.PUBLISHED, now);
    }

    void close(String reason, Instant now) {
        moveTo(JobStatus.CLOSED, now);
        statusReason = reason;
        closedAt = now;
    }

    /**
     * A new draft with the same content, for a closed post. The old closing date is dropped (it has passed): the copy
     * gets a new date, or its own 30 days, once it is published.
     */
    Job repost(Instant now) {
        requireStatus(JobStatus.CLOSED);
        Job copy = draft(employerId, details(), null, now);
        copy.repostedFrom = id;
        copy.deadline = null;
        return copy;
    }

    /** When a post closes: at the end of its closing date, or 30 days after it was first published. */
    static Instant expiryOf(Instant publishedAt, LocalDate deadline, int expiryDays) {
        return deadline != null ? endOfDay(deadline) : publishedAt.plus(Duration.ofDays(expiryDays));
    }

    /** The last microsecond of a day in Bangladesh (the database keeps microseconds). */
    static Instant endOfDay(LocalDate day) {
        return day.plusDays(1).atStartOfDay(BANGLADESH).toInstant().minusNanos(1_000);
    }

    boolean isExpired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    /** Live: published, and its time isn't over (the hourly job may not have closed it yet). */
    boolean isLive(Instant now) {
        return status == JobStatus.PUBLISHED && !isExpired(now);
    }

    /**
     * How the public job page shows the post, so a saved or applied-to link keeps working after it closes (M2-1):
     * OPEN while live, PAUSED while the employer has paused it, CLOSED once closed or its time is over. Null for a post
     * that was never public, is held for review or was blocked: the page answers 404 for those, so a post held as a
     * possible scam is never shown. Only published and paused posts ever close ({@code closeExpired}, the employer's
     * CLOSE), so a closed post with a publication date was public.
     */
    PublicState publicState(Instant now) {
        if (publishedAt == null) return null;
        return switch (status) {
            case PUBLISHED -> isExpired(now) ? PublicState.CLOSED : PublicState.OPEN;
            case PAUSED -> isExpired(now) ? PublicState.CLOSED : PublicState.PAUSED;
            case CLOSED -> PublicState.CLOSED;
            case DRAFT, IN_REVIEW, BLOCKED -> null;
        };
    }

    /** The public job page's state; see {@link #publicState}. */
    enum PublicState { OPEN, PAUSED, CLOSED }

    boolean isAwaitingVerification() {
        return status == JobStatus.DRAFT && AWAITING_VERIFICATION.equals(statusReason);
    }

    Details details() {
        return new Details(titleBn, titleEn, descriptionBn, descriptionEn, occupationCode, jobType, shift, hours,
                openings, wageMin, wageMax, wagePeriod, latitude, longitude, areaName, remote, minExperienceYears,
                List.of(skills), List.of(requiredDocuments), deadline);
    }

    /** A day's wage as a monthly amount (× 26 working days, {@link WagePeriod#monthly}); null without a wage. */
    static Integer monthly(Integer amount, WagePeriod period) {
        if (amount == null || period == null) return null;
        return period.monthly(amount);
    }

    private void requireEditable() {
        if (!isEditable()) throw ApiException.conflict("job.not-editable");
    }

    private void requireStatus(JobStatus expected) {
        if (status != expected) throw ApiException.conflict("job.status.invalid-move");
    }

    private void moveTo(JobStatus next, Instant now) {
        if (!status.canMoveTo(next)) throw ApiException.conflict("job.status.invalid-move");
        status = next;
        updatedAt = now;
    }

    /**
     * Copies the content, cleaned. A title or description given in only one language fills the other until the
     * job-post assistant (M3-5) writes both. A remote job has no map pin.
     */
    private void apply(Details d, Instant now) {
        String bnTitle = clean(d.titleBn());
        String enTitle = clean(d.titleEn());
        titleBn = bnTitle != null ? bnTitle : enTitle;
        titleEn = enTitle != null ? enTitle : bnTitle;
        String bnText = clean(d.descriptionBn());
        String enText = clean(d.descriptionEn());
        descriptionBn = bnText != null ? bnText : enText;
        descriptionEn = enText != null ? enText : bnText;
        occupationCode = clean(d.occupationCode());
        jobType = d.jobType() == null ? JobType.FULL_TIME : d.jobType();
        shift = d.shift() == null ? WorkShift.DAY : d.shift();
        hours = clean(d.hours());
        openings = d.openings() == null ? 1 : d.openings();
        wageMin = d.wageMin();
        wageMax = d.wageMax();
        wagePeriod = d.wagePeriod();
        wageMonthlyMax = monthly(wageMax, wagePeriod);
        remote = d.remote();
        latitude = remote ? null : d.latitude();
        longitude = remote ? null : d.longitude();
        areaName = clean(d.areaName());
        minExperienceYears = d.minExperienceYears();
        skills = distinctIgnoringCase(d.skills()).toArray(String[]::new);
        requiredDocuments = new LinkedHashSet<>(d.requiredDocuments()).toArray(String[]::new);
        deadline = d.deadline();
        updatedAt = now;
    }

    /** Trimmed, without blanks, and each skill once ("Driving" and "driving" are the same skill). */
    static List<String> distinctIgnoringCase(List<String> values) {
        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            String cleaned = clean(value);
            if (cleaned != null && seen.add(cleaned.toLowerCase(Locale.ROOT))) result.add(cleaned);
        }
        return result;
    }

    static String clean(String text) {
        if (text == null) return null;
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }

    @PostLoad
    @PostPersist
    void markNotNew() { isNew = false; }

    UUID getEmployerId() { return employerId; }
    String getOccupationCode() { return occupationCode; }
    String getTitleBn() { return titleBn; }
    String getTitleEn() { return titleEn; }
    String getDescriptionBn() { return descriptionBn; }
    String getDescriptionEn() { return descriptionEn; }
    JobType getJobType() { return jobType; }
    WorkShift getShift() { return shift; }
    String getHours() { return hours; }
    int getOpenings() { return openings; }
    Integer getWageMin() { return wageMin; }
    Integer getWageMax() { return wageMax; }
    WagePeriod getWagePeriod() { return wagePeriod; }
    Integer getWageMonthlyMax() { return wageMonthlyMax; }
    Double getLatitude() { return latitude; }
    Double getLongitude() { return longitude; }
    String getAreaName() { return areaName; }
    boolean isRemote() { return remote; }
    Integer getMinExperienceYears() { return minExperienceYears; }
    List<String> getSkills() { return List.of(skills); }
    List<String> getRequiredDocuments() { return List.of(requiredDocuments); }
    LocalDate getDeadline() { return deadline; }
    JobStatus getStatus() { return status; }
    String getStatusReason() { return statusReason; }
    Instant getPublishedAt() { return publishedAt; }
    Instant getExpiresAt() { return expiresAt; }
    Instant getClosedAt() { return closedAt; }
    UUID getRepostedFrom() { return repostedFrom; }
    UUID getIdempotencyKey() { return idempotencyKey; }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
}
