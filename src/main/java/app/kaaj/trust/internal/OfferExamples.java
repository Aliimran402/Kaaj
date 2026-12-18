package app.kaaj.trust.internal;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import app.kaaj.shared.ScamPatterns;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Read-only comparison with fictional examples. No access to reports, employers or previous checks. */
@Component
class OfferExamples {
    private static final List<String> EXAMPLES = List.of(
            "প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।",
            "চাকরি নিশ্চিত করতে আজই বিকাশে ৫,০০০ টাকা রেজিস্ট্রেশন ফি পাঠান।",
            "ইন্টারভিউ কার্ড পেতে আগে ৮০০ টাকা জামানত দিতে হবে।",
            "বিদেশে যেতে ভিসা প্রসেসিং ফি ১৫ হাজার টাকা আগে জমা দিন।",
            "বেতন চালু করতে আপনার মোবাইলের ওটিপি পাঠান।",
            "Pay a registration fee of Tk 500 today to reserve your interview slot.",
            "To start packing orders at home buy our starter kit for Tk 2500.",
            "Send a refundable deposit of Tk 1200 for your uniform before joining.",
            "Share your OTP to activate your salary account.",
            "Pay the visa processing fee now to secure your overseas job.",
            "Chakri confirm korte ajkei bKash e 500 taka pathan.",
            "Interview card pete age 800 taka joma dite hobe.",
            "Bashai bose kaj korte starter kit er jonno 2500 taka dite hobe.");
    private static final double MIN_MATCH = 0.62;
    private final JdbcClient jdbc;

    OfferExamples(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<String> closest(String text) {
        return matches(text).stream().findFirst();
    }

    List<String> matches(String text) {
        String query = normalize(text);
        if (query.length() < 18) return List.of();
        // Longer offers may surround a copied passage with a new business name, salary or location.
        return jdbc.sql("""
                SELECT n FROM unnest(CAST(:samples AS text[])) WITH ORDINALITY AS sample(body, n)
                WHERE word_similarity(body, :query) >= :threshold
                ORDER BY word_similarity(body, :query) DESC, n
                LIMIT 3""")
                .param("samples", EXAMPLES.stream().map(OfferExamples::normalize).toArray(String[]::new))
                .param("query", query).param("threshold", MIN_MATCH)
                .query((rs, row) -> EXAMPLES.get(rs.getInt("n") - 1)).list();
    }

    private static String normalize(String text) {
        return ScamPatterns.normalise(text).toLowerCase(Locale.ROOT)
                .replaceAll("[0-9][0-9,.]*", "0").replaceAll("[^\\p{L}\\p{M}0]+", " ").strip();
    }
}
