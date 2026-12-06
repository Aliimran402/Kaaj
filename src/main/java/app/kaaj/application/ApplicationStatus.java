package app.kaaj.application;

import java.util.EnumSet;
import java.util.Set;

/**
 * Where a job application stands, and who may move it where:
 * <pre>
 *   APPLIED ──employer opens it──▶ VIEWED ──▶ SHORTLISTED ──▶ INTERVIEWED ──▶ HIRED
 *      └───────────────┴───────────────┴──────────────┴──────▶ NOT_SELECTED
 *   any of the first four ──job seeker withdraws──▶ WITHDRAWN ──applies again (post still open)──▶ APPLIED
 * </pre>
 * The employer only moves forward (a shortlisted person can be hired straight away), and HIRED and NOT_SELECTED are
 * final. A withdrawn application is the job seeker's: the employer can't change it.
 */
public enum ApplicationStatus {
    APPLIED, VIEWED, SHORTLISTED, INTERVIEWED, HIRED, NOT_SELECTED, WITHDRAWN;

    /** Still in progress: the job seeker may withdraw, the employer may decide. */
    public static final Set<ApplicationStatus> ACTIVE = EnumSet.of(APPLIED, VIEWED, SHORTLISTED, INTERVIEWED);

    /** The statuses an employer sets by hand (VIEWED is set by opening the application). */
    public static final Set<ApplicationStatus> EMPLOYER_DECISIONS = EnumSet.of(SHORTLISTED, INTERVIEWED, HIRED, NOT_SELECTED);

    public boolean active() {
        return ACTIVE.contains(this);
    }

    /** May the employer move an application from this status to {@code next}? */
    public boolean employerCanMoveTo(ApplicationStatus next) {
        if (!active()) return false;
        if (next == VIEWED) return this == APPLIED;
        if (next == NOT_SELECTED) return true;
        return EMPLOYER_DECISIONS.contains(next) && next.ordinal() > ordinal();
    }
}
