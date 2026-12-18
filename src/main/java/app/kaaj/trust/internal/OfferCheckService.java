package app.kaaj.trust.internal;

import java.text.Normalizer;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import app.kaaj.shared.ApiException;
import app.kaaj.shared.ScamPatterns;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
class OfferCheckService {
    static final int MAX_LENGTH = 3000;
    private static final Pattern PRIVATE = Pattern.compile(
            "(?iu)(?:https?://|www\\.)\\S+|@[\\w.]+|\\p{Nd}(?:[\\s().+-]*\\p{Nd}){6}[\\p{Nd}\\s().+-]*"
            + "|(?:otp|pin|password|ওটিপি|পিন|পাসওয়ার্ড)\\s*(?:is\\s*|[:=]\\s*)?\\p{Nd}{4,}");
    private record Window(long hour, int count) {}

    private final Map<UUID, Window> requests = new ConcurrentHashMap<>();
    private final OfferExamples examples;
    private final OfferReader reader;
    private final int perHour;

    OfferCheckService(OfferExamples examples, OfferReader reader,
                      @Value("${kaaj.offer-check.per-hour:30}") int perHour) {
        this.examples = examples;
        this.reader = reader;
        this.perHour = perHour;
    }

    boolean aiEnabled() {
        return reader.enabled();
    }

    // Only the confirmed text reaches this service. Do not log or cache it, even on provider errors.
    OfferAnalysis.Result check(UUID userId, String input, OfferAnalysis.Answer answer, boolean useAi) {
        if (input == null || input.isBlank() || input.length() > MAX_LENGTH || input.indexOf('\0') >= 0) {
            throw ApiException.badRequest("offer.text", MAX_LENGTH);
        }
        String text = Normalizer.normalize(input, Normalizer.Form.NFC)
                .replaceAll("\\R+", "\n").replaceAll("\\h+", " ").strip();
        if (text.isBlank()) throw ApiException.badRequest("offer.text", MAX_LENGTH);
        long hour = Instant.now().getEpochSecond() / 3600;
        if (requests.size() >= 1000) requests.values().removeIf(w -> w.hour() < hour);
        Window window = requests.compute(userId, (id, old) ->
                new Window(hour, old == null || old.hour() != hour ? 1 : old.count() + 1));
        if (window.count() > perHour) throw ApiException.tooMany("offer.limit");

        String redacted = PRIVATE.matcher(ScamPatterns.removeContacts(text)).replaceAll("…");
        Optional<OfferReader.Reading> reading = useAi && reader.enabled() && redacted.codePoints().anyMatch(Character::isLetter)
                ? reader.read(redacted) : Optional.empty();
        return OfferAnalysis.assess(text, answer, reading, examples.closest(redacted).orElse(null));
    }
}
