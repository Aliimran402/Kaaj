package app.kaaj.job.internal;

import java.util.List;

/**
 * Model: what the AI is asked to write from an employer's sentence (context file §10.4 {@code JobDraft}, with the
 * occupation, shift and job type added). Every value is checked in Java before the employer sees it ({@link JobDrafts}).
 */
record JobDraft(
        String titleBn, String titleEn,
        String descriptionBn, String descriptionEn,
        String occupation,
        Integer openings,
        String place,
        Integer wageMin, Integer wageMax,
        Period wagePeriod,
        String hours,
        Shift shift,
        Type jobType,
        List<String> requiredSkills,
        List<String> requiredDocuments,
        List<String> benefits,
        List<String> questionsForEmployer,
        List<String> requirementsToReview) {

    /** The wage periods of §10.4. Kaaj's posts take DAY and MONTH; the others become a question. */
    enum Period { HOUR, DAY, WEEK, MONTH, PIECE }

    enum Shift { DAY, NIGHT, FLEXIBLE }

    enum Type { FULL_TIME, PART_TIME, TEMPORARY }
}
