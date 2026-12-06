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

    /** The employer's decision (shortlisted, interviewed, hired, not selected), with an optional note for the job seeker. */
    void decide(ApplicationStatus next, String note, Instant now) {
        if (!ApplicationStatus.EMPLOYER_DECISIONS.contains(next)) throw ApiException.badRequest("application.status.invalid");
        if (status == ApplicationStatus.WITHDRAWN) throw ApiException.conflict("application.withdrawn");
        if (!status.employerCanMoveTo(next)) throw ApiException.conflict("application.status.invalid-move");
        String cleaned = note == null || note.isBlank() ? null : note.strip();
        if (cleaned != null && cleaned.length() > MAX_NOTE) throw ApiException.badRequest("application.note.too-long", MAX_NOTE);
        moveTo(next, cleaned, now);
    }

    private void moveTo(ApplicationStatus next, String note, Instant now) {
        status = next;
        updatedAt = now;
        steps.add(new ApplicationStep(next, now, note));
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
