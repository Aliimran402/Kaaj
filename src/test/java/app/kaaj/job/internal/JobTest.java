package app.kaaj.job.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.job.JobStatus;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;

/** The job post status flow, the 30 days and the closing date, one test per move. Plain Java: no database, no Spring. */
class JobTest {
    static final Instant NOW = Instant.parse("2026-12-05T09:00:00Z");
    static final int DAYS = 30;

    /** A complete post: everything a post that goes live needs. */
    static Job.Details details(String title) {
        return details(title, null);
    }

    /** The same post with a closing date (the last day to apply). */
    static Job.Details details(String title, LocalDate deadline) {
        return new Job.Details(title, null, "দিনে ১০ ঘণ্টা গাড়ি চালাতে হবে", null, "driver", JobType.FULL_TIME,
                WorkShift.DAY, "08:00-18:00", 2, 15000, 20000, WagePeriod.MONTHLY, 23.89, 90.40, "Tongi, Gazipur",
                false, 2, List.of("Light vehicle driving"), List.of("CERT:cook"), deadline);
    }

    static Job draft() {
        return Job.draft(UUID.randomUUID(), details("ড্রাইভার"), null, NOW);
    }

    static Job published() {
        Job job = draft();
        job.submit(NOW);
        job.publish(NOW, DAYS);
        return job;
    }

    @Test
    void aNewPostIsADraftWithTheTitleInBothLanguagesUntilBothAreWritten() {
        Job job = draft();
        assertThat(job.getStatus()).isEqualTo(JobStatus.DRAFT);
        assertThat(job.getTitleBn()).isEqualTo("ড্রাইভার");
        assertThat(job.getTitleEn()).isEqualTo("ড্রাইভার");
        assertThat(job.getDescriptionEn()).isEqualTo(job.getDescriptionBn());
        assertThat(job.getPublishedAt()).isNull();
        assertThat(job.getExpiresAt()).isNull();
        assertThat(job.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void publishingStartsTheThirtyDays() {
        Job job = published();
        assertThat(job.getStatus()).isEqualTo(JobStatus.PUBLISHED);
        assertThat(job.getPublishedAt()).isEqualTo(NOW);
        assertThat(job.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(DAYS)));
        assertThat(job.isLive(NOW)).isTrue();
        assertThat(job.isLive(NOW.plus(Duration.ofDays(DAYS)))).isFalse();
    }

    @Test
    void pausingAndResumingKeepsTheSameThirtyDays() {
        Job job = published();
        Instant expires = job.getExpiresAt();
        job.pause(NOW.plusSeconds(60));
        assertThat(job.getStatus()).isEqualTo(JobStatus.PAUSED);
        assertThat(job.isLive(NOW.plusSeconds(60))).isFalse();

        job.resume(NOW.plus(Duration.ofDays(10)));
        assertThat(job.getStatus()).isEqualTo(JobStatus.PUBLISHED);
        assertThat(job.getExpiresAt()).isEqualTo(expires);
    }

    @Test
    void resumingAfterTheThirtyDaysClosesThePost() {
        Job job = published();
        job.pause(NOW);
        Instant later = NOW.plus(Duration.ofDays(DAYS + 1));
        job.resume(later);
        assertThat(job.getStatus()).isEqualTo(JobStatus.CLOSED);
        assertThat(job.getStatusReason()).isEqualTo(Job.EXPIRED);
        assertThat(job.getClosedAt()).isEqualTo(later);
    }

    @Test
    void publishingAgainDoesNotStartNewThirtyDays() {
        Job job = published();
        Instant expires = job.getExpiresAt();
        job.submit(NOW.plus(Duration.ofDays(5)));            // held for review (scam screening, M3-6)
        job.publish(NOW.plus(Duration.ofDays(6)), DAYS);
        assertThat(job.getPublishedAt()).isEqualTo(NOW);
        assertThat(job.getExpiresAt()).isEqualTo(expires);
    }

    @Test
    void thePublicPageShowsLivePausedAndClosedPostsButNeverOnesInReviewOrBlocked() {
        assertThat(draft().publicState(NOW)).isNull();                            // never public

        Job job = published();
        assertThat(job.publicState(NOW)).isEqualTo(Job.PublicState.OPEN);
        assertThat(job.publicState(NOW.plus(Duration.ofDays(DAYS)))).isEqualTo(Job.PublicState.CLOSED);   // time over

        job.pause(NOW);
        assertThat(job.publicState(NOW)).isEqualTo(Job.PublicState.PAUSED);
        assertThat(job.publicState(NOW.plus(Duration.ofDays(DAYS)))).isEqualTo(Job.PublicState.CLOSED);
        job.resume(NOW);

        assertThat(job.hold("REPORTED", NOW)).isTrue();                           // a possible scam stays hidden
        assertThat(job.publicState(NOW)).isNull();
        assertThat(job.block("REMOVED", NOW)).isTrue();
        assertThat(job.publicState(NOW)).isNull();

        Job closed = published();
        closed.close(Job.CLOSED_BY_EMPLOYER, NOW);
        assertThat(closed.publicState(NOW)).isEqualTo(Job.PublicState.CLOSED);
    }

    @Test
    void theEmployerClosesAPost() {
        Job job = published();
        job.close(Job.CLOSED_BY_EMPLOYER, NOW.plusSeconds(5));
        assertThat(job.getStatus()).isEqualTo(JobStatus.CLOSED);
        assertThat(job.getStatusReason()).isEqualTo(Job.CLOSED_BY_EMPLOYER);
        assertThat(job.getClosedAt()).isEqualTo(NOW.plusSeconds(5));
    }

    @Test
    void aRepostIsANewDraftWithTheSameContentAndItsOwnThirtyDays() {
        Job job = published();
        job.close(Job.EXPIRED, NOW.plus(Duration.ofDays(DAYS)));
        Instant later = NOW.plus(Duration.ofDays(40));
        Job copy = job.repost(later);
        assertThat(copy.getId()).isNotEqualTo(job.getId());
        assertThat(copy.getStatus()).isEqualTo(JobStatus.DRAFT);
        assertThat(copy.getRepostedFrom()).isEqualTo(job.getId());
        assertThat(copy.getEmployerId()).isEqualTo(job.getEmployerId());
        assertThat(copy.details()).isEqualTo(job.details());
        assertThat(copy.getPublishedAt()).isNull();
        assertThat(copy.getIdempotencyKey()).isNull();

        copy.submit(later);
        copy.publish(later, DAYS);
        assertThat(copy.getExpiresAt()).isEqualTo(later.plus(Duration.ofDays(DAYS)));
    }

    @Test
    void onlyAClosedPostCanBeReposted() {
        assertThatThrownBy(() -> published().repost(NOW))
                .isInstanceOf(ApiException.class).hasMessage("job.status.invalid-move");
        assertThatThrownBy(() -> draft().repost(NOW))
                .isInstanceOf(ApiException.class).hasMessage("job.status.invalid-move");
    }

    @Test
    void movesThatTheFlowDoesNotAllowAreRefused() {
        Job draft = draft();
        assertThatThrownBy(() -> draft.pause(NOW)).isInstanceOf(ApiException.class).hasMessage("job.status.invalid-move");
        assertThatThrownBy(() -> draft.resume(NOW)).isInstanceOf(ApiException.class).hasMessage("job.status.invalid-move");
        assertThatThrownBy(() -> draft.close(Job.CLOSED_BY_EMPLOYER, NOW))
                .isInstanceOf(ApiException.class).hasMessage("job.status.invalid-move");
        assertThatThrownBy(() -> draft.publish(NOW, DAYS))
                .isInstanceOf(ApiException.class).hasMessage("job.status.invalid-move");
        assertThat(draft.getPublishedAt()).isNull();         // a refused move changes nothing
        assertThat(draft.getStatus()).isEqualTo(JobStatus.DRAFT);

        Job closed = published();
        closed.close(Job.CLOSED_BY_EMPLOYER, NOW);
        assertThatThrownBy(() -> closed.submit(NOW)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> closed.edit(details("Edited"), NOW, DAYS))
                .isInstanceOf(ApiException.class).hasMessage("job.not-editable");
        assertThatThrownBy(() -> closed.changeDeadline(LocalDate.of(2026, 12, 31), NOW, DAYS))
                .isInstanceOf(ApiException.class).hasMessage("job.not-editable");
        assertThat(closed.getStatus()).isEqualTo(JobStatus.CLOSED);
    }

    @Test
    void editingALivePostKeepsItsStatusAndItsThirtyDays() {
        Job job = published();
        Instant expires = job.getExpiresAt();
        job.edit(details("Pickup driver"), NOW.plus(Duration.ofDays(3)), DAYS);
        assertThat(job.getStatus()).isEqualTo(JobStatus.PUBLISHED);
        assertThat(job.getTitleBn()).isEqualTo("Pickup driver");
        assertThat(job.getExpiresAt()).isEqualTo(expires);
        assertThat(job.getUpdatedAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));
    }

    @Test
    void aDraftWaitsForTheEmployersVerificationAndStopsWaitingWhenEdited() {
        Job job = draft();
        job.awaitVerification(NOW);
        assertThat(job.getStatus()).isEqualTo(JobStatus.DRAFT);
        assertThat(job.isAwaitingVerification()).isTrue();

        job.edit(details("Edited"), NOW, DAYS);
        assertThat(job.isAwaitingVerification()).isFalse();

        assertThatThrownBy(() -> published().awaitVerification(NOW))
                .isInstanceOf(ApiException.class).hasMessage("job.not-a-draft");
    }

    @Test
    void aClosingDateClosesThePostAtTheEndOfThatDayInBangladesh() {
        Job job = Job.draft(UUID.randomUUID(), details("ড্রাইভার", LocalDate.of(2026, 12, 20)), null, NOW);
        assertThat(job.getExpiresAt()).isNull();             // a draft has no end yet
        job.submit(NOW);
        job.publish(NOW, DAYS);
        // Midnight in Dhaka (UTC+6) is 18:00 UTC the day before.
        assertThat(job.getExpiresAt()).isEqualTo(Instant.parse("2026-12-20T17:59:59.999999Z"));
        assertThat(job.isLive(Instant.parse("2026-12-20T17:59:59Z"))).isTrue();
        assertThat(job.isLive(Instant.parse("2026-12-20T18:00:00Z"))).isFalse();
    }

    @Test
    void theClosingDateOfALivePostCanBeSetChangedAndRemoved() {
        Job job = published();
        Instant later = NOW.plus(Duration.ofDays(1));
        job.changeDeadline(LocalDate.of(2027, 1, 10), later, DAYS);
        assertThat(job.getDeadline()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(job.getExpiresAt()).isEqualTo(Instant.parse("2027-01-10T17:59:59.999999Z"));
        assertThat(job.getUpdatedAt()).isEqualTo(later);
        assertThat(job.getStatus()).isEqualTo(JobStatus.PUBLISHED);

        job.changeDeadline(null, later, DAYS);               // back to 30 days from the first publication
        assertThat(job.getDeadline()).isNull();
        assertThat(job.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(DAYS)));

        job.edit(details("ড্রাইভার", LocalDate.of(2026, 12, 15)), later, DAYS);   // the form can change it too
        assertThat(job.getExpiresAt()).isEqualTo(Instant.parse("2026-12-15T17:59:59.999999Z"));
    }

    @Test
    void aPausedPostResumedAfterItsClosingDateCloses() {
        Job job = published();
        job.changeDeadline(LocalDate.of(2026, 12, 10), NOW, DAYS);
        job.pause(NOW);
        job.resume(Instant.parse("2026-12-11T03:00:00Z"));     // 9 AM on 11 December in Dhaka
        assertThat(job.getStatus()).isEqualTo(JobStatus.CLOSED);
        assertThat(job.getStatusReason()).isEqualTo(Job.EXPIRED);
    }

    @Test
    void aDraftPublishedAfterItsClosingDateClosesAtOnce() {
        Job job = Job.draft(UUID.randomUUID(), details("ড্রাইভার", LocalDate.of(2026, 12, 4)), null, NOW);
        job.submit(NOW);
        job.publish(NOW, DAYS);                              // 3 PM on 5 December in Dhaka: the 4th is over
        assertThat(job.getStatus()).isEqualTo(JobStatus.CLOSED);
        assertThat(job.getStatusReason()).isEqualTo(Job.EXPIRED);
        assertThat(job.getPublishedAt()).isNull();
    }

    @Test
    void aRepostDropsTheOldClosingDate() {
        Job job = Job.draft(UUID.randomUUID(), details("ড্রাইভার", LocalDate.of(2026, 12, 20)), null, NOW);
        job.submit(NOW);
        job.publish(NOW, DAYS);
        job.close(Job.EXPIRED, job.getExpiresAt());
        Job copy = job.repost(NOW.plus(Duration.ofDays(20)));
        assertThat(copy.getDeadline()).isNull();
        assertThat(copy.getTitleBn()).isEqualTo(job.getTitleBn());
    }

    @Test
    void aRemoteJobHasNoMapPin() {
        Job.Details remote = new Job.Details("Call centre agent", null, null, null, null, null, null, null, null,
                null, null, null, 23.8, 90.4, null, true, null, null, null, null);
        Job job = Job.draft(UUID.randomUUID(), remote, null, NOW);
        assertThat(job.isRemote()).isTrue();
        assertThat(job.getLatitude()).isNull();
        assertThat(job.getLongitude()).isNull();
    }

    @Test
    void emptyFieldsGetTheDefaultsAndTextIsCleaned() {
        Job.Details sparse = new Job.Details("  Welder  ", "   ", null, null, " welder ", null, null, " ", null,
                null, null, null, null, null, "  ", false, null,
                List.of(" Welding ", "welding", "", "Arc welding"), List.of("CERT:welder", "CERT:welder"), null);
        Job job = Job.draft(UUID.randomUUID(), sparse, null, NOW);
        assertThat(job.getTitleBn()).isEqualTo("Welder");
        assertThat(job.getTitleEn()).isEqualTo("Welder");
        assertThat(job.getOccupationCode()).isEqualTo("welder");
        assertThat(job.getJobType()).isEqualTo(JobType.FULL_TIME);
        assertThat(job.getShift()).isEqualTo(WorkShift.DAY);
        assertThat(job.getOpenings()).isEqualTo(1);
        assertThat(job.getHours()).isNull();
        assertThat(job.getAreaName()).isNull();
        assertThat(job.getSkills()).containsExactly("Welding", "Arc welding");
        assertThat(job.getRequiredDocuments()).containsExactly("CERT:welder");
    }

    @Test
    void aDaysWageIsComparedAsTwentySixWorkingDays() {
        assertThat(Job.monthly(800, WagePeriod.DAILY)).isEqualTo(800 * 26);
        assertThat(Job.monthly(18000, WagePeriod.MONTHLY)).isEqualTo(18000);
        assertThat(Job.monthly(null, WagePeriod.DAILY)).isNull();
        assertThat(Job.monthly(800, null)).isNull();

        Job.Details daily = new Job.Details("Loader", null, null, null, null, JobType.TEMPORARY, WorkShift.NIGHT,
                "20:00-06:00", 5, 600, 800, WagePeriod.DAILY, null, null, null, false, null, null, null, null);
        assertThat(Job.draft(UUID.randomUUID(), daily, null, NOW).getWageMonthlyMax()).isEqualTo(800 * 26);
    }

    @Test
    void theButtonsOnMyJobsFollowTheStatus() {
        assertThat(JobViews.allowedActions(JobStatus.DRAFT)).containsExactlyInAnyOrder(
                JobViews.AllowedAction.EDIT, JobViews.AllowedAction.SUBMIT, JobViews.AllowedAction.DELETE);
        assertThat(JobViews.allowedActions(JobStatus.PUBLISHED)).containsExactlyInAnyOrder(
                JobViews.AllowedAction.EDIT, JobViews.AllowedAction.PAUSE, JobViews.AllowedAction.CLOSE);
        assertThat(JobViews.allowedActions(JobStatus.PAUSED)).containsExactlyInAnyOrder(
                JobViews.AllowedAction.EDIT, JobViews.AllowedAction.RESUME, JobViews.AllowedAction.CLOSE);
        assertThat(JobViews.allowedActions(JobStatus.CLOSED)).containsExactly(JobViews.AllowedAction.REPOST);
        assertThat(JobViews.allowedActions(JobStatus.IN_REVIEW)).isEmpty();
        assertThat(JobViews.allowedActions(JobStatus.BLOCKED)).isEmpty();
    }
}
