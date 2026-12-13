package app.kaaj.application.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.UuidV7;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.BatchSize;
import org.springframework.data.domain.Persistable;

/**
 * Model: a job seeker's application to one post (table {@code job_application}, migration V250), with its timeline.
 * Every status change goes through this class, so the rules of {@link ApplicationStatus} always hold.
 */
@Entity
@Table(name = "job_application")
class JobApplication implements Persistable<UUID> {
    static final int MAX_NOTE = 300;

    @Id private UUID id;
    private UUID jobId;
    private UUID seekerId;
    @Enumerated(EnumType.STRING) private ApplicationStatus status;
    private Instant appliedAt;
    private Instant updatedAt;

    // Loaded with the application: every view shows the timeline, and views are built after the transaction.
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "job_application_step", joinColumns = @JoinColumn(name = "application_id"))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<ApplicationStep> steps = new ArrayList<>();

    // The id is set here, not by the database, so tell Spring Data whether the row exists yet (insert vs update).
    @Transient private boolean isNew = true;

    protected JobApplication() {}

    static JobApplication apply(UUID jobId, UUID seekerId, Instant now) {
        JobApplication a = new JobApplication();
        a.id = UuidV7.next();
        a.jobId = jobId;
        a.seekerId = seekerId;
        a.status = ApplicationStatus.APPLIED;
        a.appliedAt = now;
        a.updatedAt = now;
        a.steps.add(new ApplicationStep(ApplicationStatus.APPLIED, now, null));
        return a;
    }

    /** Applying again after withdrawing: the same row, back to APPLIED, newest on "My applications". */
    void applyAgain(Instant now) {
        if (status != ApplicationStatus.WITHDRAWN) throw ApiException.conflict("application.decided");
        moveTo(ApplicationStatus.APPLIED, null, now);
        appliedAt = now;
    }

    /** The job seeker withdraws, until the employer has decided. */
    void withdraw(Instant now) {
        if (status == ApplicationStatus.WITHDRAWN) throw ApiException.conflict("application.already-withdrawn");
        if (!status.active()) throw ApiException.conflict("application.decided");
        moveTo(ApplicationStatus.WITHDRAWN, null, now);
    }

    /**
     * The employer opened the application: APPLIED becomes VIEWED.
     *
     * @return the status before, when it changed; null when nothing changed
     */
    ApplicationStatus markViewed(Instant now) {
        if (status != ApplicationStatus.APPLIED) return null;
        moveTo(ApplicationStatus.VIEWED, null, now);
        return ApplicationStatus.APPLIED;
    }

    /** A decision without interview details: shortlisted, hired or not selected. */
    void decide(ApplicationStatus next, String note, Instant now) {
        decide(next, note, null, now);
    }

    /**
     * The employer's decision (shortlisted, interviewed, hired, not selected), with an optional note for the job seeker.
     * INTERVIEWED needs the interview's date, time and place (M3-2), as the employer typed them: they are checked here
     * ({@link Interview#checked}). The other decisions take none.
     */
    void decide(ApplicationStatus next, String note, Interview interview, Instant now) {
        if (!ApplicationStatus.EMPLOYER_DECISIONS.contains(next)) throw ApiException.badRequest("application.status.invalid");
        if (status == ApplicationStatus.WITHDRAWN) throw ApiException.conflict("application.withdrawn");
        if (!status.employerCanMoveTo(next)) throw ApiException.conflict("application.status.invalid-move");
        String cleaned = note == null || note.isBlank() ? null : note.strip();
        if (cleaned != null && cleaned.length() > MAX_NOTE) throw ApiException.badRequest("application.note.too-long", MAX_NOTE);
        Interview checked = null;
        if (next == ApplicationStatus.INTERVIEWED) {
            if (interview == null) throw ApiException.badRequest("application.interview.required");
            checked = Interview.checked(interview.date(), interview.time(), interview.place(), now);
        } else if (interview != null) {
            throw ApiException.badRequest("application.interview.not-allowed");
        }
        moveTo(next, cleaned, checked, now);
    }

    private void moveTo(ApplicationStatus next, String note, Instant now) {
        moveTo(next, note, null, now);
    }

    private void moveTo(ApplicationStatus next, String note, Interview interview, Instant now) {
        status = next;
        updatedAt = now;
        steps.add(new ApplicationStep(next, now, note, interview));
    }

    /** The interview of the latest INTERVIEWED step, or null (none yet, or set before M3-2 without details). */
    Interview latestInterview() {
        for (int i = steps.size() - 1; i >= 0; i--) {
            if (steps.get(i).getStatus() == ApplicationStatus.INTERVIEWED) return steps.get(i).getInterview();
        }
        return null;
    }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }

    @PostLoad
    @PostPersist
    void markNotNew() { isNew = false; }

    UUID getJobId() { return jobId; }
    UUID getSeekerId() { return seekerId; }
    ApplicationStatus getStatus() { return status; }
    Instant getAppliedAt() { return appliedAt; }
    Instant getUpdatedAt() { return updatedAt; }
    List<ApplicationStep> getSteps() { return List.copyOf(steps); }
}
