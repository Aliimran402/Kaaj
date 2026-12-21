package app.kaaj.identity.internal;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.shared.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Throttles repeated failed logins per email address and per client IP in memory so credential stuffing cannot brute-
 * force passwords on a public deployment. Successful login clears the email's failure count immediately.
 */
@Component
class LoginLimit {
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int FORGET_FROM = 10_000;

    private record Bucket(long slot, int failures) {}

    private final int maxPerEmail;
    private final int maxPerIp;
    private final Clock clock;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Autowired
    LoginLimit(@Value("${kaaj.auth.login-failures-per-window:15}") int maxPerEmail) {
        this(maxPerEmail, Math.max(maxPerEmail * 3, maxPerEmail), Clock.systemUTC());
    }

    LoginLimit(int maxPerEmail, int maxPerIp, Clock clock) {
        this.maxPerEmail = maxPerEmail;
        this.maxPerIp = maxPerIp;
        this.clock = clock;
    }

    void check(String normalizedEmail, String ip) {
        if (maxPerEmail <= 0) return;
        long slot = currentSlot();
        if (isBlocked("email:" + normalizedEmail, slot, maxPerEmail)
                || (ip != null && !ip.isBlank() && isBlocked("ip:" + ip, slot, maxPerIp))) {
            throw ApiException.tooMany("auth.login.too-many");
        }
    }

    void recordFailure(String normalizedEmail, String ip) {
        if (maxPerEmail <= 0) return;
        long slot = currentSlot();
        if (buckets.size() >= FORGET_FROM) buckets.values().removeIf(b -> b.slot() != slot);
        increment("email:" + normalizedEmail, slot);
        if (ip != null && !ip.isBlank()) increment("ip:" + ip, slot);
    }

    void clearEmail(String normalizedEmail) {
        buckets.remove("email:" + normalizedEmail);
    }

    private boolean isBlocked(String key, long slot, int limit) {
        Bucket bucket = buckets.get(key);
        return bucket != null && bucket.slot() == slot && bucket.failures() >= limit;
    }

    private void increment(String key, long slot) {
        buckets.merge(key, new Bucket(slot, 1),
                (old, first) -> old.slot() == slot ? new Bucket(slot, old.failures() + 1) : first);
    }

    private long currentSlot() {
        return clock.millis() / WINDOW.toMillis();
    }
}
