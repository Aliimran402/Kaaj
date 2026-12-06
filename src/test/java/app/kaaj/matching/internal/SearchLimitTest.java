package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class SearchLimitTest {

    /** A clock the test moves by hand. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-06T06:00:10Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    final TestClock clock = new TestClock();
    final SearchLimit limit = new SearchLimit(60, clock);

    @Test
    void sixtySearchesAMinuteThenWaitForTheNextMinute() {
        for (int i = 0; i < 60; i++) limit.take("ip:203.0.113.7");
        assertThatThrownBy(() -> limit.take("ip:203.0.113.7")).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
            assertThat(e.code()).isEqualTo("search.too-many");
        });
        clock.now = clock.now.plusSeconds(49);   // 06:00:59, still the same minute
        assertThatThrownBy(() -> limit.take("ip:203.0.113.7")).isInstanceOf(ApiException.class);
        clock.now = clock.now.plusSeconds(1);    // 06:01:00
        limit.take("ip:203.0.113.7");
    }

    @Test
    void eachPersonAndAddressHasTheirOwnCount() {
        for (int i = 0; i < 60; i++) limit.take("ip:203.0.113.7");
        limit.take("ip:203.0.113.8");
        limit.take("user:0193c8b0-1a2b-7c3d-8e4f-5a6b7c8d9e0f");
    }

    @Test
    void stillCountsAfterForgettingPastMinutes() {
        for (int i = 0; i < 10_000; i++) limit.take("ip:10.0." + i / 250 + "." + i % 250);
        clock.now = clock.now.plusSeconds(60);   // the next search forgets the old minute
        for (int i = 0; i < 60; i++) limit.take("ip:203.0.113.7");
        assertThatThrownBy(() -> limit.take("ip:203.0.113.7")).isInstanceOf(ApiException.class);
    }
}
