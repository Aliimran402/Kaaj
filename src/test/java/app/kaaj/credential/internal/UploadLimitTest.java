package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class UploadLimitTest {

    /** A clock the test moves by hand. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-11-30T06:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void tenUploadsADayPerPerson() {
        TestClock clock = new TestClock();
        UploadLimit limit = new UploadLimit(10, clock);
        UUID rahim = UUID.randomUUID();

        for (int i = 0; i < 10; i++) limit.take(rahim);
        assertThatThrownBy(() -> limit.take(rahim)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.code()).isEqualTo("credential.upload.too-many");
            assertThat(e.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
            assertThat(e.args()).containsExactly(10);
        });
        limit.take(UUID.randomUUID());   // someone else still can

        clock.now = clock.now.plus(Duration.ofHours(24));
        limit.take(rahim);   // a day later
    }

    @Test
    void aRefusedFileDoesNotCount() {
        UploadLimit limit = new UploadLimit(1, new TestClock());
        UUID rahim = UUID.randomUUID();
        limit.take(rahim);
        limit.giveBack(rahim);
        limit.take(rahim);
        assertThatThrownBy(() -> limit.take(rahim)).hasMessage("credential.upload.too-many");
    }
}
