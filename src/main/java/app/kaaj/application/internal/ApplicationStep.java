package app.kaaj.application.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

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
    // The interview's date, time and place (M3-2, V320): only on an INTERVIEWED step, all three or none
    private LocalDate interviewDate;
    private LocalTime interviewTime;
    private String interviewPlace;

    protected ApplicationStep() {}

    ApplicationStep(ApplicationStatus status, Instant at, String note) {
        this(status, at, note, null);
    }

    ApplicationStep(ApplicationStatus status, Instant at, String note, Interview interview) {
        this.status = status;
        this.at = at;
        this.note = note;
        if (interview != null) {
            this.interviewDate = interview.date();
            this.interviewTime = interview.time();
            this.interviewPlace = interview.place();
        }
    }

    ApplicationStatus getStatus() { return status; }
    Instant getAt() { return at; }
    /** What the employer wrote with this change, for the job seeker; null for most steps. */
    String getNote() { return note; }

    /** When and where the interview is, on an INTERVIEWED step set since M3-2; null otherwise. */
    Interview getInterview() {
        return interviewDate == null ? null : new Interview(interviewDate, interviewTime, interviewPlace);
    }
}
