package app.kaaj.seeker.internal;

import java.util.Optional;

/**
 * Reads a voice note with an AI: the recording (and the browser's transcript, if any) into a {@link VoiceReading}.
 * {@link GeminiVoiceReader} in the app; tests replace it with a stub.
 */
interface VoiceReader {

    /** Whether an AI is set up (a GEMINI_API_KEY). Without one the voice profile uses the rules in {@link VoiceFacts}. */
    boolean enabled();

    /**
     * @param wav        the recording (16 kHz mono WAV), or null when only the transcript was sent
     * @param transcript what the browser's speech recognition heard, or null
     * @param language   "bn" or "en": the language the job seeker chose to speak
     * @return the reading, or empty when the AI couldn't read it (no key, the free quota, a timeout)
     */
    Optional<VoiceReading> read(byte[] wav, String transcript, String language);

    default Optional<VoiceReading> readAnswer(byte[] wav, String transcript, String language, String question) {
        return read(wav, transcript, language);
    }
}
