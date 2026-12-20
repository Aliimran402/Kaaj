package app.kaaj.seeker.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;

import app.kaaj.identity.CurrentUser;
import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controller: the AI voice profile (M3-3). Only SEEKER accounts reach /api/v1/seeker/** (SecurityConfig). Reading a
 * voice note saves nothing: the job seeker reviews the suggestions and saves them with the profile form.
 */
@RestController
@RequestMapping("/api/v1/seeker/voice-profile")
class VoiceProfileController {

    /** The suggested values; null or empty for anything that wasn't said. */
    record VoiceFieldsView(String fullName, String phone, String homeArea, String preferredArea,
                           String primaryOccupation, List<String> otherOccupations, List<String> skills,
                           Integer experienceYears, EducationLevel educationLevel, Set<Language> languages,
                           Integer expectedWageMin, Integer expectedWageMax, WagePeriod wagePeriod, JobType jobType,
                           Set<WorkShift> shifts) {

        static VoiceFieldsView of(VoiceDraft d) {
            return new VoiceFieldsView(d.fullName(), d.phone(), d.homeArea(), d.preferredArea(), d.primaryOccupation(),
                    d.otherOccupations(), d.skills(), d.experienceYears(), d.educationLevel(), d.languages(),
                    d.expectedWageMin(), d.expectedWageMax(), d.wagePeriod(), d.jobType(), d.shifts());
        }
    }

    /** What the voice note said: the words, where the suggestions came from, the suggestions, and what wasn't said. */
    record VoiceProfileView(String transcript, VoiceProfileService.Source source, VoiceFieldsView fields,
                            List<String> heard, List<String> notHeard) {

        static VoiceProfileView of(VoiceProfileService.Result result) {
            VoiceDraft draft = result.draft();
            return new VoiceProfileView(result.transcript(), result.source(), VoiceFieldsView.of(draft), draft.heard(),
                    draft.notHeard());
        }
    }

    private final VoiceProfileService voice;
    private final CurrentUser currentUser;

    VoiceProfileController(VoiceProfileService voice, CurrentUser currentUser) {
        this.voice = voice;
        this.currentUser = currentUser;
    }

    /** Whether an AI listens to the recording (otherwise the browser's speech recognition is needed), and the limits. */
    @GetMapping("/settings")
    VoiceProfileService.Settings settings() {
        return voice.settings();
    }

    /**
     * Reads a voice note: {@code audio} (16 kHz mono WAV, up to 90 seconds) and/or {@code transcript} (what the
     * browser heard, up to 3000 characters), and {@code language} ("bn" or "en").
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    VoiceProfileView read(@RequestParam(value = "audio", required = false) MultipartFile audio,
                          @RequestParam(value = "transcript", required = false) String transcript,
                          @RequestParam(value = "language", defaultValue = "bn") String language,
                          @RequestParam(value = "question", required = false) String question) {
        byte[] wav;
        try {
            wav = audio == null || audio.isEmpty() ? null : audio.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the recording", e);
        }
        return VoiceProfileView.of(voice.read(currentUser.id(), wav, transcript, language, question));
    }
}
