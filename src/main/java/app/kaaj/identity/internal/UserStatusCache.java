package app.kaaj.identity.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Whether a signed-in user is still active, checked on every request ({@link SuspendedUserFilter}) but read from the
 * database at most every 30 seconds per user. Suspending a user on this server clears their entry, so it takes effect on
 * their very next request.
 */
@Component
class UserStatusCache {

    static final Duration KEEP_FOR = Duration.ofSeconds(30);
    private static final int FORGET_FROM = 10_000;

    private record Entry(boolean active, Instant checkedAt) {}

    private final AppUserRepository users;
    private final Clock clock;
    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();

    @Autowired
    UserStatusCache(AppUserRepository users) {
        this(users, Clock.systemUTC());
    }

    UserStatusCache(AppUserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    boolean isActive(UUID userId) {
        Instant now = clock.instant();
        Entry entry = entries.get(userId);
        if (entry == null || Duration.between(entry.checkedAt(), now).compareTo(KEEP_FOR) > 0) {
            if (entries.size() >= FORGET_FROM) entries.clear();
            entry = new Entry(users.findById(userId).map(AppUser::isActive).orElse(false), now);
            entries.put(userId, entry);
        }
        return entry.active();
    }

    void forget(UUID userId) {
        entries.remove(userId);
    }
}
