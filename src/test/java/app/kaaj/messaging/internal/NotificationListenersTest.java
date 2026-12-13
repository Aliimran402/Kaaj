package app.kaaj.messaging.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

/** The job-match distance, without a database. */
class NotificationListenersTest {

    @Test
    void distancesAreStraightLineKilometres() {
        // Tongi to Mirpur 10 is about 13 km; Dhaka to Chattogram about 213 km in a straight line
        assertThat(NotificationListeners.haversineKm(23.90, 90.40, 23.8069, 90.3687)).isCloseTo(10.9, within(0.5));
        assertThat(NotificationListeners.haversineKm(23.81, 90.41, 22.35, 91.80)).isCloseTo(213, within(5.0));
        assertThat(NotificationListeners.haversineKm(23.9, 90.4, 23.9, 90.4)).isZero();
    }
}
