package app.kaaj.credential.internal;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import app.kaaj.shared.DocumentCode;
import org.springframework.stereotype.Component;

/**
 * Model: the rules that decide a document after Gemini has read it. Plain Java, no AI, so every rule is tested:
 * <ul>
 *   <li>the name matches the profile's name ({@link NameMatcher}, Jaro-Winkler 0.9);</li>
 *   <li>the document hasn't expired;</li>
 *   <li>the number has the format of its type ({@link NumberFormats});</li>
 *   <li>the trade named by the private certificate is known;</li>
 *   <li>every field the decision relies on was read with a confidence of at least {@link #MIN_CONFIDENCE};</li>
 *   <li>the same number isn't verified on another account.</li>
 * </ul>
 * All pass: {@code VERIFIED}. Confidently expired: {@code EXPIRED} (an expired document is refused). Anything else:
 * {@code NEEDS_REVIEW}, with the reasons; the person can retake the photo, or an admin takes a quick look.
 */
@Component
class CredentialVerifier {
    static final double MIN_CONFIDENCE = 0.8;

    /** What the rules need besides the reading. {@code numberVerifiedElsewhere} gets the number's {@link NumberFormats#key}. */
    record Context(String profileName, LocalDate today, Predicate<String> numberVerifiedElsewhere) {}

    /**
     * The result. {@code codes} are what the document proves; they count only once it is verified (an admin sees
     * them as a suggestion for a document in review).
     */
    record Decision(DocumentStatus status, List<ReasonCode> reasons, List<DocumentCode> codes, LocalDate expiresOn,
                    String category, String numberKey, double nameScore) {

        /** Gemini couldn't read the document: an admin looks, or the person retakes the photo. */
        static Decision unreadable() {
            return new Decision(DocumentStatus.NEEDS_REVIEW, List.of(ReasonCode.UNREADABLE), List.of(), null, null,
                    null, 0);
        }
    }

    private final TradeMatcher trades;

    CredentialVerifier(TradeMatcher trades) {
        this.trades = trades;
    }

    Decision decide(CredentialReading reading, Context context) {
        Set<ReasonCode> reasons = new LinkedHashSet<>();
        CredentialReading.Confidence confidence = reading.confidence() == null
                ? new CredentialReading.Confidence(0d, 0d, 0d, 0d, 0d) : reading.confidence();

        if (reading.kind() != CredentialReading.Kind.PRIVATE_TRAINING_CERT
                && reading.kind() != CredentialReading.Kind.PRIVATE_VOCATIONAL_CERT) {
            return new Decision(DocumentStatus.REJECTED, List.of(ReasonCode.WRONG_TYPE), List.of(), null, null, null, 0);
        }

        // The name
        String printed = clean(reading.holderName());
        String latin = clean(reading.holderNameLatin());
        double nameScore = 0;
        if (printed == null && latin == null) {
            reasons.add(ReasonCode.NAME_MISSING);
        } else if (clean(context.profileName()) == null) {
            reasons.add(ReasonCode.NO_PROFILE);
        } else {
            nameScore = NameMatcher.score(context.profileName(), printed, latin);
            if (nameScore < NameMatcher.MATCH) reasons.add(ReasonCode.NAME_MISMATCH);
            if (low(confidence.holderName())) reasons.add(ReasonCode.LOW_CONFIDENCE);
        }

        // The number
        String number = NumberFormats.normalize(clean(reading.number()));
        String numberKey = NumberFormats.key(number);
        if (!NumberFormats.valid(number)) {
            reasons.add(ReasonCode.NUMBER_FORMAT);
        } else {
            if (low(confidence.number())) reasons.add(ReasonCode.LOW_CONFIDENCE);
            if (numberKey != null && context.numberVerifiedElsewhere().test(numberKey)) reasons.add(ReasonCode.DUPLICATE);
        }

        // The trade or course shown on the certificate
        String category = clean(reading.category());
        List<DocumentCode> codes = trades.occupationFor(category)
                .map(code -> List.of(DocumentCode.certificate(code))).orElse(List.of());
        if (codes.isEmpty()) reasons.add(ReasonCode.CATEGORY_UNKNOWN);
        else if (low(confidence.category())) reasons.add(ReasonCode.LOW_CONFIDENCE);

        // Some private courses issue certificates with an expiry date.
        LocalDate expiresOn = date(reading.expiryDate()).orElse(null);
        boolean expired = false;
        if (expiresOn != null && low(confidence.expiryDate())) {
            reasons.add(ReasonCode.LOW_CONFIDENCE);
        } else if (expiresOn != null && expiresOn.isBefore(context.today())) {
            expired = true;
            reasons.add(ReasonCode.EXPIRED);
        }

        DocumentStatus status = expired ? DocumentStatus.EXPIRED
                : reasons.isEmpty() ? DocumentStatus.VERIFIED : DocumentStatus.NEEDS_REVIEW;
        return new Decision(status, List.copyOf(reasons), codes, expiresOn, category, numberKey, nameScore);
    }

    private static boolean low(Double confidence) {
        return CredentialReading.Confidence.of(confidence) < MIN_CONFIDENCE;
    }

    /** An ISO date (2027-05-31), Bangla digits allowed; empty when there is none or it isn't a real date. */
    static Optional<LocalDate> date(String text) {
        String value = NumberFormats.normalize(clean(text));
        if (value == null) return Optional.empty();
        try {
            return Optional.of(LocalDate.parse(value));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    static String clean(String text) {
        if (text == null) return null;
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
