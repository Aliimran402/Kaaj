package app.kaaj.seeker.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;

/** The profile's rules and the completeness meter. Plain Java: no database, no Spring. */
class SeekerProfileTest {
    static final Instant NOW = Instant.parse("2026-11-29T06:00:00Z");
    static final YearMonth THIS_MONTH = YearMonth.of(2026, 11);

    /** Only the four required fields. */
    static SeekerProfile.Details required() {
        return new SeekerProfile.Details("Md. Rakib Hasan", "01712-345678", "Mirpur 10, Dhaka", null, null,
                List.of(), "driver", List.of(), List.of(), null, null, null, null, null, null, null, null, List.of(),
                true, List.of());
    }

    /** Everything filled in, like Rakib in the Figma design. */
    static SeekerProfile.Details complete() {
        return new SeekerProfile.Details("Md. Rakib Hasan", "01712-345678", "Mirpur 10, Dhaka", 23.8069, 90.3687,
                List.of(Language.BANGLA, Language.ENGLISH_BASIC), "driver", List.of("pickup-driver"),
                List.of("Heavy vehicle driving", "Route knowledge – Dhaka", "Vehicle maintenance"), 6,
                EducationLevel.SSC, "Mirpur Model School", "Dhaka city", 22_000, 28_000, WagePeriod.MONTHLY,
                JobType.FULL_TIME, List.of(WorkShift.DAY), true,
                List.of(new SeekerProfile.Job("Driver", "Bismillah Transport", "Dhaka", YearMonth.of(2020, 1), null,
                        "Safe passenger and goods transport across Dhaka")));
    }

    static SeekerProfile create(SeekerProfile.Details details) {
        return SeekerProfile.create(UUID.randomUUID(), details, THIS_MONTH, NOW);
    }

    @Test
    void cleansWhatTheSeekerTyped() {
        SeekerProfile profile = create(new SeekerProfile.Details("  Md. Rakib Hasan ", "+880 1712-345678",
                " Mirpur 10, Dhaka ", 23.8, null, List.of(Language.ENGLISH_BASIC, Language.BANGLA), "driver",
                List.of("pickup-driver", "driver", "Pickup-Driver", " "),
                List.of("Driving", " driving ", "", "Route knowledge"), 6, null, "  ", "", null, null, null, null,
                List.of(WorkShift.NIGHT, WorkShift.DAY, WorkShift.DAY), true, List.of()));

        assertThat(profile.getFullName()).isEqualTo("Md. Rakib Hasan");
        assertThat(profile.getPhone()).isEqualTo("01712345678");
        assertThat(profile.getHomeArea()).isEqualTo("Mirpur 10, Dhaka");
        assertThat(profile.getHomeLatitude()).as("a pin needs both numbers").isNull();
        assertThat(profile.getOtherOccupations()).as("no repeats, not the primary one").containsExactly("pickup-driver");
        assertThat(profile.getSkills()).containsExactly("Driving", "Route knowledge");
        assertThat(profile.getLanguages()).containsExactly(Language.BANGLA, Language.ENGLISH_BASIC);
        assertThat(profile.getShifts()).containsExactly(WorkShift.DAY, WorkShift.NIGHT);
        assertThat(profile.getInstitution()).isNull();
        assertThat(profile.getPreferredArea()).isNull();
        assertThat(profile.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void onlyBangladeshiMobileNumbersAreAccepted() {
        assertThat(SeekerProfile.phone("01712 345 678")).isEqualTo("01712345678");
        assertThat(SeekerProfile.phone("8801912345678")).isEqualTo("01912345678");
        for (String wrong : List.of("01212345678", "12345", "0171234567", "+44 7700 900123")) {
            assertThatThrownBy(() -> SeekerProfile.phone(wrong)).as(wrong)
                    .isInstanceOf(ApiException.class).hasMessage("seeker.phone.invalid");
        }
    }

    @Test
    void theRequiredFieldsAloneGiveThirtySixPercentAndTheMeterListsTheRestBiggestFirst() {
        SeekerProfile profile = create(required());

        assertThat(profile.completeness()).isEqualTo(36);   // name 8 + phone 8 + home 6 + occupation 14
        assertThat(profile.missing()).extracting(Completeness.Missing::field).containsExactly(
                "photo", "skills", "education", "expectedWage", "experienceYears", "shifts", "preferredArea", "jobType");
        assertThat(profile.missing()).extracting(Completeness.Missing::points).containsExactly(10, 10, 10, 10, 8, 8, 6, 2);
    }

    @Test
    void aCompleteProfileWithAPhotoIsAHundredPercent() {
        assertThat(Completeness.totalPoints()).isEqualTo(100);
        SeekerProfile profile = create(complete());
        assertThat(profile.completeness()).isEqualTo(90);
        assertThat(profile.missing()).extracting(Completeness.Missing::field).containsExactly("photo");

        profile.attachPhoto("photo-a.jpg", NOW);
        assertThat(profile.completeness()).isEqualTo(100);
        assertThat(profile.missing()).isEmpty();
        assertThat(profile.toSummary().hasPhoto()).isTrue();
        assertThat(profile.toSummary().occupations()).containsExactly("driver", "pickup-driver");
    }

    @Test
    void savingTheFormAgainClearsWhatWasEmptied() {
        SeekerProfile profile = create(complete());
        profile.update(required(), THIS_MONTH, NOW.plusSeconds(60));

        assertThat(profile.getEducationLevel()).isNull();
        assertThat(profile.getSkills()).isEmpty();
        assertThat(profile.getExpectedWageMin()).isNull();
        assertThat(profile.getWagePeriod()).as("no wage, no period").isNull();
        assertThat(profile.getExperiences()).isEmpty();
        assertThat(profile.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(profile.completeness()).isEqualTo(36);
    }

    @Test
    void theExpectedWageNeedsTheLowestBelowTheHighestAndIsMonthlyUnlessSaidOtherwise() {
        assertThatThrownBy(() -> create(withWage(30_000, 20_000, null)))
                .isInstanceOf(ApiException.class).hasMessage("seeker.wage.range");

        SeekerProfile onlyMax = create(withWage(null, 25_000, null));
        assertThat(onlyMax.getWagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(onlyMax.missing()).extracting(Completeness.Missing::field).doesNotContain("expectedWage");

        assertThat(create(withWage(700, 900, WagePeriod.DAILY)).getWagePeriod()).isEqualTo(WagePeriod.DAILY);
        assertThat(create(withWage(null, null, WagePeriod.DAILY)).getWagePeriod()).isNull();
    }

    @Test
    void workHistoryDatesMustMakeSense() {
        SeekerProfile current = create(withJobs(job(YearMonth.of(2020, 1), null)));
        assertThat(current.getExperiences()).singleElement().satisfies(job -> {
            assertThat(job.isCurrent()).isTrue();
            assertThat(job.getStart()).isEqualTo(YearMonth.of(2020, 1));
            assertThat(job.getEmployerName()).isEqualTo("Bismillah Transport");
        });
        assertThat(create(withJobs(job(THIS_MONTH, THIS_MONTH))).getExperiences()).hasSize(1);

        assertThatThrownBy(() -> create(withJobs(job(THIS_MONTH.plusMonths(1), null))))
                .isInstanceOf(ApiException.class).hasMessage("seeker.experience.future");
        assertThatThrownBy(() -> create(withJobs(job(YearMonth.of(2020, 1), THIS_MONTH.plusMonths(2)))))
                .isInstanceOf(ApiException.class).hasMessage("seeker.experience.future");
        assertThatThrownBy(() -> create(withJobs(job(YearMonth.of(2022, 5), YearMonth.of(2021, 1)))))
                .isInstanceOf(ApiException.class).hasMessage("seeker.experience.dates");
        assertThatThrownBy(() -> create(withJobs(new SeekerProfile.Job(" ", null, null, YearMonth.of(2020, 1), null, null))))
                .isInstanceOf(ApiException.class).hasMessage("seeker.experience.incomplete");
        List<SeekerProfile.Job> eleven = Collections.nCopies(11, job(YearMonth.of(2020, 1), YearMonth.of(2021, 1)));
        assertThatThrownBy(() -> create(withJobs(eleven.toArray(SeekerProfile.Job[]::new))))
                .isInstanceOf(ApiException.class).hasMessage("seeker.experience.too-many");
    }

    @Test
    void listsHaveLimits() {
        List<String> sixteenSkills = new ArrayList<>();
        for (int i = 0; i < 16; i++) sixteenSkills.add("Skill " + i);
        SeekerProfile.Details d = required();
        assertThatThrownBy(() -> create(new SeekerProfile.Details(d.fullName(), d.phone(), d.homeArea(), null, null,
                Set.of(), "driver", List.of(), sixteenSkills, null, null, null, null, null, null, null, null, Set.of(),
                true, List.of())))
                .isInstanceOf(ApiException.class).hasMessage("seeker.skills.too-many");
        assertThatThrownBy(() -> create(new SeekerProfile.Details(d.fullName(), d.phone(), d.homeArea(), null, null,
                Set.of(), "driver", List.of("cook", "waiter", "cleaner", "loader", "tailor"), List.of(), null, null,
                null, null, null, null, null, null, Set.of(), true, List.of())))
                .isInstanceOf(ApiException.class).hasMessage("seeker.occupations.too-many");
    }

    @Test
    void theRequiredFieldsCannotBeBlank() {
        SeekerProfile.Details d = required();
        assertThatThrownBy(() -> create(new SeekerProfile.Details(d.fullName(), d.phone(), "  ", null, null, Set.of(),
                "driver", List.of(), List.of(), null, null, null, null, null, null, null, null, Set.of(), true,
                List.of())))
                .isInstanceOf(ApiException.class).hasMessage("seeker.required-missing");
    }

    @Test
    void aNewPhotoReplacesTheOldOne() {
        SeekerProfile profile = create(required());
        assertThat(profile.attachPhoto("photo-1.jpg", NOW)).isNull();
        assertThat(profile.attachPhoto("photo-2.jpg", NOW)).isEqualTo("photo-1.jpg");
        assertThat(profile.removePhoto(NOW)).isEqualTo("photo-2.jpg");
        assertThat(profile.getPhotoKey()).isNull();
    }

    // ---- helpers

    static SeekerProfile.Job job(YearMonth start, YearMonth end) {
        return new SeekerProfile.Job("Driver", " Bismillah Transport ", "Dhaka", start, end, null);
    }

    static SeekerProfile.Details withJobs(SeekerProfile.Job... jobs) {
        SeekerProfile.Details d = required();
        return new SeekerProfile.Details(d.fullName(), d.phone(), d.homeArea(), null, null, Set.of(), "driver",
                List.of(), List.of(), null, null, null, null, null, null, null, null, Set.of(), true, List.of(jobs));
    }

    static SeekerProfile.Details withWage(Integer min, Integer max, WagePeriod period) {
        SeekerProfile.Details d = required();
        return new SeekerProfile.Details(d.fullName(), d.phone(), d.homeArea(), null, null, Set.of(), "driver",
                List.of(), List.of(), null, null, null, null, min, max, period, null, Set.of(), true, List.of());
    }
}
