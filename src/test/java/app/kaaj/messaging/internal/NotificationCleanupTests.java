package app.kaaj.messaging.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import app.kaaj.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The nightly cleanup deletes notifications read more than 90 days ago, and never an unread one. Needs Docker. */
@SpringBootTest
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class NotificationCleanupTests {

    @Autowired NotificationCleanup cleanup;
    @Autowired JdbcClient jdbc;

    @Test
    void readLongAgoGoesUnreadAndRecentlyReadStay() {
        UUID user = jdbc.sql("""
                        INSERT INTO app_user (email, email_verified, password_hash, role)
                        VALUES (:email, true, 'x', 'SEEKER') RETURNING id""")
                .param("email", "seeker-" + UUID.randomUUID() + "@test.kaaj").query(UUID.class).single();
        UUID readLongAgo = notification(user, "now() - interval '91 days'", "now() - interval '120 days'");
        UUID readLately = notification(user, "now() - interval '89 days'", "now() - interval '120 days'");
        UUID unreadOld = notification(user, "NULL", "now() - interval '400 days'");

        cleanup.deleteOldReadNotifications();

        List<UUID> left = jdbc.sql("SELECT id FROM notification WHERE user_id = :user")
                .param("user", user).query(UUID.class).list();
        assertThat(left).containsExactlyInAnyOrder(readLately, unreadOld).doesNotContain(readLongAgo);
    }

    private UUID notification(UUID user, String readAt, String createdAt) {
        return jdbc.sql("""
                        INSERT INTO notification (user_id, type, params, read_at, created_at, updated_at)
                        VALUES (:user, 'EMPLOYER_VERIFIED', '{}', %s, %s, %s) RETURNING id"""
                        .formatted(readAt, createdAt, createdAt))
                .param("user", user).query(UUID.class).single();
    }
}
