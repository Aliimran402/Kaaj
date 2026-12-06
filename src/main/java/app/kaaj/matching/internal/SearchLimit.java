package app.kaaj.matching.internal;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.shared.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * At most {@code kaaj.search.per-minute} searches in one clock minute per person, or per network address for guests:
 * plenty for anyone scrolling through results, too few for a program copying every post (context file §19). Counted in
 * memory: a restart forgets the counts, which is fine on one server. Minutes that have passed are forgotten once many
 * addresses have been counted.
 */
@Component
class SearchLimit {
    private static final int FORGET_FROM = 10_000;

    private record Window(long minute, int count) {}

    private final int perMinute;
    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Autowired
    SearchLimit(@Value("${kaaj.search.per-minute:60}") int perMinute) {
        this(perMinute, Clock.systemUTC());
    }

    SearchLimit(int perMinute, Clock clock) {
        this.perMinute = perMinute;
        this.clock = clock;
    }

    /** Counts one search for {@code key} ("user:…" or "ip:…"), or throws 429 {@code search.too-many}. */
    void take(String key) {
        long minute = clock.millis() / 60_000;
        if (windows.size() >= FORGET_FROM) windows.values().removeIf(window -> window.minute() != minute);
        Window window = windows.merge(key, new Window(minute, 1),
                (old, first) -> old.minute() == minute ? new Window(minute, old.count() + 1) : first);
        if (window.count() > perMinute) throw ApiException.tooMany("search.too-many");
    }
}
