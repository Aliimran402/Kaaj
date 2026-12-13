package app.kaaj.matching.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Model: the last ranked feed of each job seeker, in memory, for {@link #TTL}, so the next pages continue the same
 * list instead of a new ranking that may repeat or skip posts. The first page is always ranked afresh. At most
 * {@link #MAX_USERS} feeds are kept; a restart only means the next page is ranked again.
 */
@Component
class FeedCache {
    static final Duration TTL = Duration.ofMinutes(10);
    static final int MAX_USERS = 1000;

    /** One ranked feed: {@code id} goes into the page cursors. */
    record Snapshot(String id, Instant at, List<Feed.Item> items, boolean personalised, int needDocuments) {}

    private final Map<UUID, Snapshot> feeds = new ConcurrentHashMap<>();

    /** The job seeker's feed with this id, while it is fresh. */
    Snapshot get(UUID userId, String id, Instant now) {
        Snapshot snapshot = feeds.get(userId);
        if (snapshot == null || !snapshot.id().equals(id) || snapshot.at().plus(TTL).isBefore(now)) return null;
        return snapshot;
    }

    void put(UUID userId, Snapshot snapshot) {
        feeds.put(userId, snapshot);
        if (feeds.size() > MAX_USERS) {
            Instant old = snapshot.at().minus(TTL);
            feeds.values().removeIf(s -> s.at().isBefore(old));
            while (feeds.size() > MAX_USERS) {
                feeds.entrySet().stream().min(Comparator.comparing(e -> e.getValue().at()))
                        .ifPresent(oldest -> feeds.remove(oldest.getKey(), oldest.getValue()));
            }
        }
    }

    /** The profile, its documents or the travel radius changed: the next page ranks again. */
    void forget(UUID userId) {
        feeds.remove(userId);
    }
}
