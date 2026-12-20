package app.kaaj.seeker.internal;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Model: what a job seeker said about themselves in a voice note, as read by Gemini (Spring AI structured output) or by
 * the rules in {@link VoiceFacts}. Raw: values are checked and turned into profile values by {@link VoiceDraft#from}.
 * Everything is null or empty when it wasn't said; nothing is guessed.
 *
 * @param transcript    what was said, word for word, in the language spoken
 * @param occupations   Taxonomy occupation codes (or names), the main one first
 * @param educationLevel an {@code EducationLevel} name
 * @param languages     {@code Language} names
 * @param wagePeriod    DAILY or MONTHLY
 * @param jobType       a {@code JobType} name
 * @param shifts        {@code WorkShift} names
 */
record VoiceReading(
        String transcript,
        String fullName,
        String phone,
        String homeArea,
        String preferredArea,
        List<String> occupations,
        List<String> skills,
        @Schema(nullable = true) Integer experienceYears,
        String educationLevel,
        List<String> languages,
        @Schema(nullable = true) Integer expectedWageMin,
        @Schema(nullable = true) Integer expectedWageMax,
        String wagePeriod,
        String jobType,
        List<String> shifts) {

    static VoiceReading empty(String transcript) {
        return new VoiceReading(transcript, null, null, null, null, List.of(), List.of(), null, null, List.of(), null,
                null, null, null, List.of());
    }
}
