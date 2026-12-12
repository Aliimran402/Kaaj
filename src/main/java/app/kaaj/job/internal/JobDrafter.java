package app.kaaj.job.internal;

import java.util.Optional;

/**
 * Model: asks an AI to turn an employer's sentence into a {@link JobDraft} (M3-5). Empty when no AI is set up, when it
 * is too slow or when its answer can't be read: the assistant then writes the draft from templates.
 */
interface JobDrafter {

    /**
     * @param text     the employer's sentence, with contact details already removed
     * @param language {@code Bangla} or {@code English}: the language of the questions for the employer
     */
    Optional<JobDraft> draft(String text, String language);
}
