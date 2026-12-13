package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.kaaj.matching.NewMatchesFound;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model (data access): who was told about which new post ({@code match_notice}, V310), with the daily cap, and the
 * {@link NewMatchesFound} event, in one transaction so that listeners hear it only after the rows are saved.
 */
@Component
class MatchNotices {
    static final ZoneId BANGLADESH = ZoneId.of("Asia/Dhaka");

    /** A job seeker the post suits, with their score. */
    record Pick(UUID userId, double score) {}

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    MatchNotices(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    /**
     * Records the picks, best first, leaving out anyone already told about this post or already told about
     * {@code perDay} posts today (Bangladesh time), and announces the rest.
     *
     * @return the job seekers who will be told
     */
    @Transactional
    public List<UUID> record(UUID jobId, List<Pick> picks, Instant now, int perDay) {
        Instant dayStart = LocalDate.ofInstant(now, BANGLADESH).atStartOfDay(BANGLADESH).toInstant();
        List<UUID> told = new ArrayList<>();
        for (Pick pick : picks) {
            long today = jdbc.sql("SELECT count(*) FROM match_notice WHERE user_id = :user AND notified_at >= :since")
                    .param("user", pick.userId()).param("since", dayStart.atOffset(ZoneOffset.UTC))
                    .query(Long.class).single();
            if (today >= perDay) continue;
            int added = jdbc.sql("""
                    INSERT INTO match_notice (user_id, job_id, score, notified_at) VALUES (:user, :job, :score, :at)
                    ON CONFLICT (user_id, job_id) DO NOTHING""")
                    .param("user", pick.userId()).param("job", jobId)
                    .param("score", (float) Math.clamp(pick.score(), 0.0, 1.0))
                    .param("at", now.atOffset(ZoneOffset.UTC)).update();
            if (added == 1) told.add(pick.userId());
        }
        if (!told.isEmpty()) events.publishEvent(new NewMatchesFound(jobId, List.copyOf(told), now));
        return told;
    }
}
