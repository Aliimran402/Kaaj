package app.kaaj.seeker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WagePeriodTest {

    @Test
    void aDaysWageCountsTwentySixTimesInAMonth() {
        assertThat(WagePeriod.WORKING_DAYS).isEqualTo(26);
        assertThat(WagePeriod.DAILY.monthly(1_000)).isEqualTo(26_000);
        assertThat(WagePeriod.DAILY.monthly(700)).isEqualTo(18_200);
        assertThat(WagePeriod.MONTHLY.monthly(18_000)).isEqualTo(18_000);
    }
}
