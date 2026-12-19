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
