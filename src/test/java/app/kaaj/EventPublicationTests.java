package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The event publication registry: an after-commit event is saved with the transaction that publishes it; a finished
 * one is deleted, and one whose listener failed stays, to be sent again at the next start. Made-up events. Needs
 * Docker.
 */
@SpringBootTest
@Import({TestDatabase.class, EventPublicationTests.Listeners.class})
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused-the-test-database-has-its-own",
        "kaaj.codes.secret=test-secret-0123456789abcdef",
        "kaaj.mail.log-only=true",
        "kaaj.files.dir=target/test-uploads",
        "spring.docker.compose.enabled=false"
})
class EventPublicationTests {

    record WorkDone(UUID id) {}

    record WorkFailed(UUID id) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class Listeners {
        static final AtomicInteger done = new AtomicInteger();
        static final AtomicInteger failed = new AtomicInteger();

        @Bean
        Object eventPublicationListeners() {
            return new Object() {
                @ApplicationModuleListener
                void on(WorkDone event) {
                    done.incrementAndGet();
                }

                @ApplicationModuleListener
                void on(WorkFailed event) {
                    failed.incrementAndGet();
                    throw new IllegalStateException("made-up failure");
                }
            };
        }
    }

    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcClient jdbc;

    @Test
    void aFinishedEventIsDeletedAndAFailedOneIsKept() {
        UUID doneId = UUID.randomUUID();
        UUID failedId = UUID.randomUUID();
        int doneBefore = Listeners.done.get();
        int failedBefore = Listeners.failed.get();

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new WorkDone(doneId));
            events.publishEvent(new WorkFailed(failedId));
            // saved in the same transaction, before any listener ran
            assertThat(publications(doneId)).isOne();
            assertThat(publications(failedId)).isOne();
        });

        await().atMost(Duration.ofSeconds(10)).until(() -> Listeners.done.get() > doneBefore
                && Listeners.failed.get() > failedBefore);
        await().atMost(Duration.ofSeconds(10)).until(() -> publications(doneId) == 0);
        assertThat(jdbc.sql("SELECT count(*) FROM event_publication WHERE serialized_event LIKE :id AND completion_date IS NULL")
                .param("id", "%" + failedId + "%").query(Long.class).single()).isOne();
    }

    private long publications(UUID id) {
        return jdbc.sql("SELECT count(*) FROM event_publication WHERE serialized_event LIKE :id")
                .param("id", "%" + id + "%").query(Long.class).single();
    }
}
