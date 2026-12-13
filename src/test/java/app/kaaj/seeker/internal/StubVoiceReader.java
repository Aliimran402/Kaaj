package app.kaaj.seeker.internal;

import java.util.List;
import java.util.Optional;

/**
 * A stand-in for Gemini in tests: off unless a test turns it on, then it answers what the test set. Public so the flow
 * tests in {@code app.kaaj} can use it, like M1-1's {@code StubCredentialReader}.
 */
public class StubVoiceReader implements VoiceReader {
    private static volatile boolean on;
    private static volatile VoiceReading answer;
    private static volatile byte[] lastAudio;

    /** The AI is off: the voice profile reads the browser's transcript with the rules. */
    public static void off() {
        on = false;
        answer = null;
        lastAudio = null;
    }

    /** The AI is on and hears this. {@code null} as the answer means it fails (the free quota, a timeout). */
    public static void hears(String transcript, String fullName, List<String> occupations, Integer years,
                             Integer wageMin, Integer wageMax) {
        on = true;
        answer = transcript == null ? null : new VoiceReading(transcript, fullName, null, null, null, occupations,
                List.of(), years, null, List.of(), wageMin, wageMax, "MONTHLY", null, List.of());
    }

    /** The recording the last call got, or null. */
    public static byte[] lastAudio() {
        return lastAudio;
    }

    @Override
    public boolean enabled() {
        return on;
    }

    @Override
    public Optional<VoiceReading> read(byte[] wav, String transcript, String language) {
        lastAudio = wav;
        return Optional.ofNullable(answer);
    }
}
