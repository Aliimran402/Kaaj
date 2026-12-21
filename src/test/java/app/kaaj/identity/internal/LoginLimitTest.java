package app.kaaj.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import app.kaaj.shared.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class LoginLimitTest {

    @Test
    void blocksAfterRepeatedFailuresAndClearsOnSuccess() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-21T06:00:00Z"), ZoneOffset.UTC);
        LoginLimit limit = new LoginLimit(3, 10, clock);

        limit.recordFailure("worker@example.test", "10.0.0.1");
        limit.recordFailure("worker@example.test", "10.0.0.1");
        assertThatCode(() -> limit.check("worker@example.test", "10.0.0.1")).doesNotThrowAnyException();

        limit.recordFailure("worker@example.test", "10.0.0.1");
        assertThatThrownBy(() -> limit.check("worker@example.test", "10.0.0.1"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(ex.code()).isEqualTo("auth.login.too-many");
                });

        // Another email on the same IP is still allowed until the IP ceiling is hit
        assertThatCode(() -> limit.check("other@example.test", "10.0.0.1")).doesNotThrowAnyException();

        limit.clearEmail("worker@example.test");
        assertThatCode(() -> limit.check("worker@example.test", "10.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void resetsInTheNextWindowAndEnforcesIpCap() {
        Instant start = Instant.parse("2026-12-21T06:00:00Z");
        Instant[] now = { start };
        Clock clock = new Clock() {
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return now[0]; }
        };
        LoginLimit limit = new LoginLimit(2, 3, clock);

        limit.recordFailure("a@example.test", "10.0.0.2");
        limit.recordFailure("b@example.test", "10.0.0.2");
        limit.recordFailure("c@example.test", "10.0.0.2");
        assertThatThrownBy(() -> limit.check("d@example.test", "10.0.0.2"))
                .isInstanceOf(ApiException.class).hasMessage("auth.login.too-many");

        now[0] = start.plus(Duration.ofMinutes(16));
        assertThatCode(() -> limit.check("d@example.test", "10.0.0.2")).doesNotThrowAnyException();
    }
}
