package app.kaaj.application.internal;

import static app.kaaj.application.ApplicationStatus.APPLIED;
import static app.kaaj.application.ApplicationStatus.HIRED;
import static app.kaaj.application.ApplicationStatus.INTERVIEWED;
import static app.kaaj.application.ApplicationStatus.NOT_SELECTED;
import static app.kaaj.application.ApplicationStatus.SHORTLISTED;
import static app.kaaj.application.ApplicationStatus.VIEWED;
import static app.kaaj.application.ApplicationStatus.WITHDRAWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;

/** The application status flow, one rule per test. Plain Java: no database, no Spring. */
class JobApplicationTest {
    static final Instant T0 = Instant.parse("2026-12-06T04:00:00Z");   // 10:00 in Bangladesh
    static final Interview INTERVIEW = new Interview(LocalDate.parse("2026-12-08"), LocalTime.parse("10:30"), "Tongi office");

    static JobApplication applied() {
        return JobApplication.apply(UUID.randomUUID(), UUID.randomUUID(), T0);
    }

    @Test
    void aNewApplicationIsAppliedWithOneTimelineStep() {
        JobApplication application = applied();
        assertThat(application.getStatus()).isEqualTo(APPLIED);
        assertThat(application.getAppliedAt()).isEqualTo(T0);
        assertThat(application.getSteps()).extracting(ApplicationStep::getStatus).containsExactly(APPLIED);
    }

    @Test
    void theEmployerMovesItForwardAndTheJobSeekerSeesEveryStepWithTheNote() {
        JobApplication application = applied();
        assertThat(application.markViewed(T0.plusSeconds(60))).isEqualTo(APPLIED);
        assertThat(application.markViewed(T0.plusSeconds(120))).as("opening it again changes nothing").isNull();
        application.decide(SHORTLISTED, "  Interview on Sunday, 10 am, Tongi office ", T0.plusSeconds(180));
        application.decide(INTERVIEWED, null, INTERVIEW, T0.plusSeconds(240));
        application.decide(HIRED, "", T0.plusSeconds(300));

        assertThat(application.getStatus()).isEqualTo(HIRED);
        assertThat(application.getUpdatedAt()).isEqualTo(T0.plusSeconds(300));
        assertThat(application.getSteps()).extracting(ApplicationStep::getStatus)
                .containsExactly(APPLIED, VIEWED, SHORTLISTED, INTERVIEWED, HIRED);
        assertThat(application.getSteps()).extracting(ApplicationStep::getNote)
                .containsExactly(null, null, "Interview on Sunday, 10 am, Tongi office", null, null);
    }

    @Test
    void theEmployerOnlyMovesForwardAndCanSkipSteps() {
        assertThat(APPLIED.employerCanMoveTo(HIRED)).as("hired straight from the application").isTrue();
        assertThat(SHORTLISTED.employerCanMoveTo(HIRED)).isTrue();
        assertThat(INTERVIEWED.employerCanMoveTo(SHORTLISTED)).as("no going back").isFalse();
        assertThat(INTERVIEWED.employerCanMoveTo(NOT_SELECTED)).isTrue();
        assertThat(VIEWED.employerCanMoveTo(VIEWED)).isFalse();
        for (ApplicationStatus finished : new ApplicationStatus[] {HIRED, NOT_SELECTED, WITHDRAWN}) {
            for (ApplicationStatus next : ApplicationStatus.values()) {
                assertThat(finished.employerCanMoveTo(next)).as(finished + " → " + next).isFalse();
            }
        }

        JobApplication application = applied();
        application.decide(INTERVIEWED, null, INTERVIEW, T0);
        assertThatThrownBy(() -> application.decide(SHORTLISTED, null, T0))
                .isInstanceOf(ApiException.class).hasMessage("application.status.invalid-move");
        assertThatThrownBy(() -> application.decide(VIEWED, null, T0))
                .isInstanceOf(ApiException.class).hasMessage("application.status.invalid");
        assertThatThrownBy(() -> application.decide(SHORTLISTED, "x".repeat(301), T0))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void theJobSeekerWithdrawsUntilADecisionAndCanApplyAgain() {
        JobApplication application = applied();
        application.decide(SHORTLISTED, null, T0.plusSeconds(60));
        application.withdraw(T0.plusSeconds(120));
        assertThat(application.getStatus()).isEqualTo(WITHDRAWN);
        assertThatThrownBy(() -> application.withdraw(T0)).hasMessage("application.already-withdrawn");
        assertThatThrownBy(() -> application.decide(HIRED, null, T0)).hasMessage("application.withdrawn");
        assertThat(application.markViewed(T0)).isNull();

        application.applyAgain(T0.plusSeconds(600));
        assertThat(application.getStatus()).isEqualTo(APPLIED);
        assertThat(application.getAppliedAt()).isEqualTo(T0.plusSeconds(600));
        assertThat(application.getSteps()).extracting(ApplicationStep::getStatus)
                .containsExactly(APPLIED, SHORTLISTED, WITHDRAWN, APPLIED);
    }

    @Test
    void afterADecisionTheJobSeekerCanNeitherWithdrawNorApplyAgain() {
        JobApplication hired = applied();
        hired.decide(HIRED, null, T0);
        assertThatThrownBy(() -> hired.withdraw(T0)).hasMessage("application.decided");
        assertThatThrownBy(() -> hired.applyAgain(T0)).hasMessage("application.decided");

        JobApplication rejected = applied();
        rejected.decide(NOT_SELECTED, "The post is filled", T0);
        assertThatThrownBy(() -> rejected.withdraw(T0)).hasMessage("application.decided");
        assertThat(rejected.getStatus().active()).isFalse();
    }

    @Test
    void anInterviewNeedsADateATimeAndAPlaceThatTheJobSeekerSees() {
        JobApplication application = applied();
        assertThatThrownBy(() -> application.decide(INTERVIEWED, null, T0))
                .isInstanceOf(ApiException.class).hasMessage("application.interview.required");
        assertThatThrownBy(() -> application.decide(INTERVIEWED, null,
                new Interview(LocalDate.parse("2026-12-08"), null, "Tongi office"), T0))
                .hasMessage("application.interview.required");
        assertThatThrownBy(() -> application.decide(INTERVIEWED, null,
                new Interview(LocalDate.parse("2026-12-08"), LocalTime.parse("10:30"), "  x "), T0))
                .hasMessage("application.interview.required");
        assertThatThrownBy(() -> application.decide(INTERVIEWED, null,
                new Interview(LocalDate.parse("2026-12-08"), LocalTime.parse("10:30"), "x".repeat(201)), T0))
                .hasMessage("application.interview.place-too-long");
        // T0 is 10:00 on 6 December in Bangladesh: 09:59 that day has passed, 10:00 hasn't
        assertThatThrownBy(() -> application.decide(INTERVIEWED, null,
                new Interview(LocalDate.parse("2026-12-06"), LocalTime.parse("09:59"), "Tongi office"), T0))
                .hasMessage("application.interview.past");
        assertThatThrownBy(() -> application.decide(INTERVIEWED, null,
                new Interview(LocalDate.parse("2027-02-05"), LocalTime.parse("10:00"), "Tongi office"), T0))
                .as("more than 60 days ahead").hasMessage("application.interview.too-far");
        assertThatThrownBy(() -> application.decide(SHORTLISTED, null, INTERVIEW, T0))
                .hasMessage("application.interview.not-allowed");
        assertThat(application.getSteps()).as("nothing changed").hasSize(1);

        application.decide(INTERVIEWED, " Bring your licence ",
                new Interview(LocalDate.parse("2026-12-06"), LocalTime.parse("10:00:42"), "  Karim Transport, Tongi  "), T0);
        assertThat(application.getStatus()).isEqualTo(INTERVIEWED);
        assertThat(application.latestInterview()).isEqualTo(
                new Interview(LocalDate.parse("2026-12-06"), LocalTime.parse("10:00"), "Karim Transport, Tongi"));
        assertThat(application.getSteps().getLast().getNote()).isEqualTo("Bring your licence");
        assertThat(application.getSteps().getFirst().getInterview()).isNull();
    }
}
