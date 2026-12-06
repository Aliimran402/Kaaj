package app.kaaj.application.internal;

import java.time.Instant;

import app.kaaj.application.ApplicationStatus;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Model: one entry of an application's timeline (a row in {@code job_application_step}). */
@Embeddable
class ApplicationStep {
    @Enumerated(EnumType.STRING) private ApplicationStatus status;
    private Instant at;
    private String note;

    protected ApplicationStep() {}

    ApplicationStep(ApplicationStatus status, Instant at, String note) {
        this.status = status;
        this.at = at;
        this.note = note;
    }

    ApplicationStatus getStatus() { return status; }
    Instant getAt() { return at; }
    /** What the employer wrote with this change, for the job seeker; null for most steps. */
    String getNote() { return note; }
}
