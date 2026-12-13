package app.kaaj.seeker.internal;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.shared.ApiException;
import app.kaaj.shared.Taxonomy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Model: reads a job seeker's voice note into suggested profile values (M3-3). Nothing is saved: neither the recording
 * nor the values. With an AI (a Gemini key) the recording is read by {@link VoiceReader}; without one, or when the AI
 * fails, the browser's transcript is read by {@link VoiceFacts}. The rules also fill what the AI left out.
 */
@Service
class VoiceProfileService {

    /** Where the suggestions came from: Gemini, or Kaaj's rules on the browser's transcript. */
    enum Source { AI, RULES }

    record Result(String transcript, Source source, VoiceDraft draft) {}

    /** What the web app needs to know before recording. */
    record Settings(boolean aiEnabled, int maxSeconds, int perDay) {}

    static final int MAX_SECONDS = 90;
    /** 90 seconds of 16 kHz mono 16-bit audio is 2.9 MB; a little room for the header and the recorder stopping late. */
    static final int MAX_BYTES = 3 * 1024 * 1024;
    static final int MAX_TRANSCRIPT = 3000;

    private final VoiceReader reader;
    private final Taxonomy taxonomy;
    private final int perDay;
    /** Readings per job seeker today (Bangladesh day), in this server's memory, like the other daily limits. */
    private final Map<UUID, int[]> today = new ConcurrentHashMap<>();
    private volatile LocalDate day = LocalDate.now(SeekerProfileService.BANGLADESH);

    VoiceProfileService(VoiceReader reader, Taxonomy taxonomy, @Value("${kaaj.voice.per-day:10}") int perDay) {
        this.reader = reader;
        this.taxonomy = taxonomy;
        this.perDay = perDay;
    }

    Settings settings() {
        return new Settings(reader.enabled(), MAX_SECONDS, perDay);
    }

    /**
     * @param wav        the recording as 16 kHz mono WAV, or null
     * @param transcript what the browser heard (or what the job seeker typed), or null
     * @param language   "bn" or "en"
     */
    Result read(UUID userId, byte[] wav, String transcript, String language) {
        String text = transcript == null ? "" : transcript.strip();
        boolean hasAudio = wav != null && wav.length > 0;
        if (!hasAudio && text.isEmpty()) throw ApiException.badRequest("voice.nothing");
        if (text.length() > MAX_TRANSCRIPT) throw ApiException.badRequest("voice.transcript.too-long", MAX_TRANSCRIPT);
        if (hasAudio) checkAudio(wav);
        if (!hasAudio || !reader.enabled()) {
            if (text.isEmpty()) throw ApiException.badRequest("voice.transcript-needed");
        }
        String lang = "en".equals(language) ? "en" : "bn";
        count(userId);

        boolean spokeBangla = "bn".equals(lang);
        Optional<VoiceReading> ai = reader.enabled()
                ? reader.read(hasAudio ? wav : null, text.isEmpty() ? null : text, lang) : Optional.empty();
        if (ai.isPresent()) {
            VoiceReading fromAi = ai.get();
            String heard = fromAi.transcript() == null || fromAi.transcript().isBlank() ? text : fromAi.transcript().strip();
            VoiceReading combined = VoiceDraft.fillGaps(fromAi, VoiceFacts.read(heard, taxonomy, spokeBangla));
            return new Result(heard, Source.AI, VoiceDraft.from(combined, taxonomy));
        }
        if (text.isEmpty()) throw ApiException.badRequest("voice.transcript-needed");   // the AI failed and no words
        return new Result(text, Source.RULES, VoiceDraft.from(VoiceFacts.read(text, taxonomy, spokeBangla), taxonomy));
    }

    /** A WAV file ("RIFF....WAVE") of at most 90 seconds, judged from its own header. */
    static void checkAudio(byte[] wav) {
        if (wav.length > MAX_BYTES) throw ApiException.tooLarge("voice.audio.too-large", MAX_BYTES / (1024 * 1024));
        if (wav.length < 44 || !"RIFF".equals(ascii(wav, 0)) || !"WAVE".equals(ascii(wav, 8))) {
            throw ApiException.badRequest("voice.audio.wrong-type");
        }
        int byteRate = littleEndian(wav, 28);
        if (byteRate <= 0) throw ApiException.badRequest("voice.audio.wrong-type");
        double seconds = (wav.length - 44) / (double) byteRate;
        if (seconds > MAX_SECONDS + 5) throw ApiException.badRequest("voice.audio.too-long", MAX_SECONDS);
    }

    private void count(UUID userId) {
        LocalDate now = LocalDate.now(SeekerProfileService.BANGLADESH);
        if (!now.equals(day)) {
            today.clear();
            day = now;
        }
        int[] used = today.computeIfAbsent(userId, id -> new int[1]);
        synchronized (used) {
            if (used[0] >= perDay) throw ApiException.tooMany("voice.limit", perDay);
            used[0]++;
        }
    }

    private static String ascii(byte[] bytes, int from) {
        return new String(bytes, from, 4, java.nio.charset.StandardCharsets.US_ASCII);
    }

    private static int littleEndian(byte[] bytes, int from) {
        return (bytes[from] & 0xFF) | (bytes[from + 1] & 0xFF) << 8 | (bytes[from + 2] & 0xFF) << 16
                | (bytes[from + 3] & 0xFF) << 24;
    }
}
