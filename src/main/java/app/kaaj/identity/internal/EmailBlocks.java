package app.kaaj.identity.internal;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DecimalStyle;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import app.kaaj.shared.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Model: after an admin deletes an account, its email can't make a new account (email sign-up or Google) until the
 * time the admin chose, 30 seconds to 1 day ({@link UserAdminService}).
 * <p>
 * The block lives in the deletion's own {@code USER_DELETED} audit row: {@code details.blockedUntil} and
 * {@code details.emailKey}, a keyed hash of the email, so the row still holds no email. No table of its own: a new
 * migration in the shared range (V2) would be "out of order" on every existing database. Once the block is over, a sweep
 * removes {@code emailKey} from the row.
 * <p>
 * Gmail ignores dots and anything after "+" in the name, so those spellings of the same Gmail address count as one.
 */
@Component
class EmailBlocks {
    private static final Logger log = LoggerFactory.getLogger(EmailBlocks.class);

    /** The longest block an admin can choose; a block is looked up only in rows this recent. */
    static final Duration MAX = Duration.ofDays(1);
    static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    private final JdbcClient jdbc;
    private final byte[] secret;

    EmailBlocks(JdbcClient jdbc, @Value("${kaaj.codes.secret}") String secret) {
        this.jdbc = jdbc;
        this.secret = ("email-block|" + secret).getBytes(StandardCharsets.UTF_8);
    }

    /** The same email however it is written: lower case; for Gmail also without dots and "+anything" in the name. */
    static String canonical(String email) {
        String lower = email.strip().toLowerCase(Locale.ROOT);
        int at = lower.lastIndexOf('@');
        if (at < 1) return lower;
        String name = lower.substring(0, at);
        String domain = lower.substring(at + 1);
        if (!domain.equals("gmail.com") && !domain.equals("googlemail.com")) return lower;
        int plus = name.indexOf('+');
        if (plus >= 0) name = name.substring(0, plus);
        return name.replace(".", "") + "@gmail.com";
    }

    /** What the audit row keeps instead of the email: an HMAC of {@link #canonical} with the server's secret. */
    String key(String email) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical(email).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Until when this email can't make a new account; empty when it can. */
    Optional<Instant> blockedUntil(String email) {
        return jdbc.sql("""
                        SELECT max((details->>'blockedUntil')::timestamptz) FROM audit_log
                        WHERE action = 'USER_DELETED' AND details->>'emailKey' = :key
                          AND created_at > now() - (:max * interval '1 second')
                        """)
                .param("key", key(email))
                .param("max", MAX.toSeconds() + 60)
                .query((rs, row) -> Optional.ofNullable(rs.getTimestamp(1)).map(java.sql.Timestamp::toInstant))
                .single()
                .filter(until -> until.isAfter(Instant.now()));
    }

    /**
     * 403 {@code auth.email.blocked} while the block lasts: "You have been banned by an admin. Try again after 12
     * minutes." The arguments are the time left in words, in the request's language, and in whole seconds (the Google
     * sign-in redirect passes those on to the login page).
     */
    void check(String email) {
        blockedUntil(email).ifPresent(until -> {
            Duration wait = waitLeft(until, Instant.now());
            throw new ApiException(HttpStatus.FORBIDDEN, "auth.email.blocked",
                    duration(wait, LocaleContextHolder.getLocale()), wait.toSeconds());
        });
    }

    /** The time left, rounded up: in seconds under a minute ("45 seconds"), otherwise in minutes ("12 minutes"). */
    static Duration waitLeft(Instant until, Instant now) {
        long seconds = Math.max(1, Math.ceilDiv(Duration.between(now, until).toMillis(), 1000));
        return seconds < 60 ? Duration.ofSeconds(seconds) : Duration.ofMinutes(Math.ceilDiv(seconds, 60));
    }

    /** "1 day", "1 hour 30 minutes", "30 seconds"; in Bangla "১ দিন", "১ ঘণ্টা ৩০ মিনিট", "৩০ সেকেন্ড". */
    static String duration(Duration length, Locale locale) {
        boolean bangla = "bn".equals(locale.getLanguage());
        long days = length.toDaysPart(), hours = length.toHoursPart(), minutes = length.toMinutesPart(),
                seconds = length.toSecondsPart();
        List<String> parts = new ArrayList<>();
        if (days > 0) parts.add(bangla ? days + " দিন" : days + (days == 1 ? " day" : " days"));
        if (hours > 0) parts.add(bangla ? hours + " ঘণ্টা" : hours + (hours == 1 ? " hour" : " hours"));
        if (minutes > 0) parts.add(bangla ? minutes + " মিনিট" : minutes + (minutes == 1 ? " minute" : " minutes"));
        if (seconds > 0 || parts.isEmpty()) {
            parts.add(bangla ? seconds + " সেকেন্ড" : seconds + (seconds == 1 ? " second" : " seconds"));
        }
        String text = String.join(" ", parts);
        return bangla ? banglaDigits(text) : text;
    }

    static String banglaDigits(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) out.append(c >= '0' && c <= '9' ? (char) ('০' + (c - '0')) : c);
        return out.toString();
    }

    /** For example "13 Dec, 8:30:05 PM" (Dhaka time); Bangla gets Bangla digits. Seconds count: a block can be 30 s. */
    static String formatTime(Instant at, Locale locale) {
        Locale language = "bn".equals(locale.getLanguage()) ? Locale.forLanguageTag("bn-BD") : Locale.ENGLISH;
        DateTimeFormatter format = DateTimeFormatter.ofPattern("d MMM, h:mm:ss a", language).withZone(DHAKA);
        if (language.getLanguage().equals("bn")) format = format.withDecimalStyle(DecimalStyle.STANDARD.withZeroDigit('০'));
        return format.format(at);
    }

    /** Every 10 minutes: blocks that are over no longer need the email's hash. */
    @Scheduled(fixedDelay = 600_000, initialDelay = 60_000)
    void forgetEndedBlocks() {
        int rows = jdbc.sql("""
                UPDATE audit_log SET details = details - 'emailKey'
                WHERE action = 'USER_DELETED' AND details->>'emailKey' IS NOT NULL
                  AND (details->>'blockedUntil')::timestamptz < now()
                """).update();
        if (rows > 0) log.debug("Removed the email key from {} ended email blocks", rows);
    }
}
