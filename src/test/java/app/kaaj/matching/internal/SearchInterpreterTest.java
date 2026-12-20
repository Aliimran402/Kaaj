package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;

class SearchInterpreterTest {
    private final SearchInterpreter search = new SearchInterpreter(TestTaxonomy.INSTANCE);

    @Test
    void respectsRejectionsEvenWhenTheModelRepeatsTheRejectedValue() {
        var hints = new SearchInterpreter.Hints(null, "Uttara", WorkShift.NIGHT, JobType.PART_TIME, null);
        for (String text : new String[]{
                "No night shifts, only day shifts", "day shift, not night", "rater shift na, sudhu diner shift chai",
                "আমি রাতের শিফট চাই না। শুধু দিনের শিফট চাই।", "রাতের শিফট বাদ দিন, দিনের শিফট চাই"}) {
            var edit = search.parse(text, hints);
            assertThat(edit.shift()).as(text).isEqualTo(WorkShift.DAY);
            assertThat(edit.clear()).as(text).doesNotContain("shift");
            assertThat(edit.shiftOptions()).isEmpty();
        }
        assertThat(search.parse("Not day shift, night shift", null).shift()).isEqualTo(WorkShift.NIGHT);
        assertThat(search.parse("Full-time work, not part-time", hints).jobType()).isEqualTo(JobType.FULL_TIME);
        assertThat(search.parse("পার্ট টাইম নয়, ফুল টাইম", hints).jobType()).isEqualTo(JobType.FULL_TIME);
        var area = search.parse("driver jobs in Mirpur, not Uttara", hints);
        assertThat(area.area()).isEqualTo("Mirpur");
        assertThat(area.askArea()).isFalse();
    }

    @Test
    void asksForAPositiveChoiceRatherThanGuessing() {
        var hints = new SearchInterpreter.Hints(null, null, WorkShift.NIGHT, JobType.PART_TIME, null);
        var edit = search.parse("No night shifts, no part-time", hints);
        assertThat(edit.shift()).isNull();
        assertThat(edit.jobType()).isNull();
        assertThat(edit.shiftOptions()).containsExactlyInAnyOrder(WorkShift.DAY, WorkShift.FLEXIBLE);
        assertThat(edit.jobTypeOptions()).containsExactlyInAnyOrder(JobType.FULL_TIME, JobType.TEMPORARY);
        assertThat(search.parse("day shift or night shift", null).shiftOptions())
                .containsExactlyInAnyOrder(WorkShift.DAY, WorkShift.NIGHT);
        assertThat(search.parse("any shift", null).shiftOptions()).isEmpty();
    }

    @Test
    void payDoesNotComeFromSchedulesOrRejectedAmounts() {
        for (String text : new String[]{
                "Day shift driver in Mirpur, 5 days a week, at least 20000 taka monthly",
                "9 to 5 driver job, minimum Tk 20000 a month", "9:00-17:00, Tk 20k per month",
                "সপ্তাহে ৫ দিন কাজ। মাসে কমপক্ষে ২০ হাজার টাকা চাই।",
                "soptah e 5 din, mashe 20 hajar taka", "5 years of experience, 20,000 monthly within 3 km"}) {
            var edit = search.parse(text, null);
            assertThat(edit.wageMin()).as(text).isEqualTo(20000);
            assertThat(edit.wagePeriod()).as(text).isEqualTo(WagePeriod.MONTHLY);
        }
        assertThat(search.parse("Not 20,000, make that at least 25,000 taka per month", null).wageMin()).isEqualTo(25000);
        assertThat(search.parse("20k, actually 25k", null).wageMin()).isEqualTo(25000);
        assertThat(search.parse("মাসে ২০ হাজার নয়, ২৫ হাজার", null).wageMin()).isEqualTo(25000);
        assertThat(search.parse("5 days a week, 9 to 5", null).wageMin()).isNull();
        assertThat(search.parse("Mirpur 5 days a week, 20000 monthly", null).area()).isEqualTo("Mirpur");
        assertThat(search.parse("20000 day shift", null).wageMin()).isEqualTo(20000);
        assertThat(search.parse("18000 to 22000 taka monthly", null).wageMin()).isEqualTo(18000);
        assertThat(search.parse("ডেলিভারি কাজ", null).shift()).isNull();
        assertThat(search.parse("minimum 900 taka per day", null).wageMin()).isEqualTo(900);
        assertThat(search.parse("18000", null).wageMin()).isEqualTo(18000);
    }

    @Test
    void parsesOneEditWithoutSupplyingUnspecifiedValues() {
        var edit = search.parse("Part-time driver near Mirpur 10, night shift, at least 20,000 per month within 3 km", null);
        assertThat(edit.occupation()).isEqualTo("driver");
        assertThat(edit.area()).isEqualTo("Mirpur 10");
        assertThat(edit.askArea()).isFalse();
        assertThat(edit.wageMin()).isEqualTo(20000);
        assertThat(edit.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(edit.guaranteed()).isTrue();
        assertThat(edit.shift()).isEqualTo(WorkShift.NIGHT);
        assertThat(edit.jobType()).isEqualTo(JobType.PART_TIME);
        assertThat(edit.radiusKm()).isEqualTo(3);
        assertThat(search.parse("8 hour shift, 5 years experience, Tk 22k monthly", null).wageMin()).isEqualTo(22000);
        assertThat(search.parse("Mirpur 20,000 per month", null).wageMin()).isEqualTo(20000);
        assertThat(search.parse("Mirpur 20,000 per month", null).area()).isEqualTo("Mirpur");
        var followUp = search.parse("মাসে ২১ হাজার টাকা চাই", null);
        assertThat(followUp.wageMin()).isEqualTo(21000);
        assertThat(followUp.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(followUp.radiusKm()).isNull();
        assertThat(followUp.shift()).isNull();
        assertThat(search.parse("any shift, remove pay", null).clear()).containsExactlyInAnyOrder("shift", "wageMin");
        assertThat(search.parse("সব বাদ", null).reset()).isTrue();
    }

    @Test
    void ambiguousFiltersStayUnresolvedAndUnsupportedHintsCannotInventValues() {
        assertThat(search.parse("Mirpur or Uttara", null).askArea()).isTrue();
        var edit = search.parse("work in Anywhere for 750 taka",
                new SearchInterpreter.Hints("invented", "Mirpur", null, null, null));
        assertThat(edit.askArea()).isTrue();
        assertThat(edit.occupation()).isNull();
        assertThat(edit.area()).isNull();
        assertThat(edit.wagePeriod()).isNull();
        assertThat(edit.wageMin()).isEqualTo(750);
        for (String invalid : new String[]{"0 km", "১০১ কিমি", "monthly 10000001", "-5 taka", "2.5 km"}) {
            assertThatThrownBy(() -> search.parse(invalid, null)).as(invalid).isInstanceOf(ApiException.class);
        }
    }
}
