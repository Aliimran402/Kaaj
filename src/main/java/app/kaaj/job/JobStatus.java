package app.kaaj.job;

/**
 * The job post status flow, kept in one place:
 * <pre>
 *   DRAFT ──submit──▶ IN_REVIEW ──publish──▶ PUBLISHED ◀──resume── PAUSED
 *                         │                      │   └────pause────▲
 *                         └──▶ BLOCKED            └──close, or 30 days──▶ CLOSED ──repost──▶ a new DRAFT
 * </pre>
 * Until scam screening (M3-6) exists, a submitted post goes from IN_REVIEW to PUBLISHED at once
 * ({@code kaaj.jobs.auto-publish}). Screening will also hold a live post (back to IN_REVIEW) or block it.
 * Suspending an employer blocks their live and paused posts (reason {@code EMPLOYER_SUSPENDED}); reactivating them puts
 * those posts back as PAUSED (BLOCKED → PAUSED), for the employer to resume.
 */
public enum JobStatus {
    DRAFT, IN_REVIEW, PUBLISHED, PAUSED, CLOSED, BLOCKED;

    public boolean canMoveTo(JobStatus next) {
        return switch (this) {
            case DRAFT -> next == IN_REVIEW;
            case IN_REVIEW -> next == PUBLISHED || next == BLOCKED || next == CLOSED;
            case PUBLISHED -> next == PAUSED || next == CLOSED || next == IN_REVIEW || next == BLOCKED;
            case PAUSED -> next == PUBLISHED || next == CLOSED || next == IN_REVIEW || next == BLOCKED;
            case BLOCKED -> next == PUBLISHED || next == PAUSED || next == CLOSED;
            case CLOSED -> false;
        };
    }

    /** Job seekers can find and open the post. */
    public boolean live() {
        return this == PUBLISHED;
    }
}
