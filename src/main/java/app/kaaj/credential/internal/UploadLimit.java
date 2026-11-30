package app.kaaj.credential.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.shared.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * At most {@code kaaj.credentials.uploads-per-day} uploads and retakes per job seeker in any 24 hours: each one is a
 * Gemini call, and the free quota is shared by everyone. Kept in memory: a restart forgets the counts, which is fine for
 * protecting a daily quota on one server.
 */
@Component
class UploadLimit {
    private static final Duration WINDOW = Duration.ofDays(1);

    private final int perDay;
    private final Clock clock;
    private final Map<UUID, Deque<Instant>> uploads = new ConcurrentHashMap<>();

    @Autowired
    UploadLimit(@Value("${kaaj.credentials.uploads-per-day:10}") int perDay) {
        this(perDay, Clock.systemUTC());
    }

    UploadLimit(int perDay, Clock clock) {
        this.perDay = perDay;
        this.clock = clock;
    }

    /** Counts one upload, or throws 429 {@code credential.upload.too-many} when the person has used them all. */
    void take(UUID userId) {
        Instant now = clock.instant();
        Deque<Instant> times = uploads.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && !times.peekFirst().isAfter(now.minus(WINDOW))) times.pollFirst();
            if (times.size() >= perDay) throw ApiException.tooMany("credential.upload.too-many", perDay);
            times.addLast(now);
        }
    }

    /** Gives the last upload back: the file was refused (wrong type, too large) before anything was read. */
    void giveBack(UUID userId) {
        Deque<Instant> times = uploads.get(userId);
        if (times == null) return;
        synchronized (times) {
            times.pollLast();
        }
    }
}
