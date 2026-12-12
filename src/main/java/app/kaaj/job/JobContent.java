package app.kaaj.job;

import java.time.Instant;
import java.util.UUID;

import app.kaaj.seeker.WagePeriod;

/**
 * The text and the facts of a post that the rule checks and scam screening look at, and that a moderator reads in the
 * case queue (features M3-5 and M3-6). {@code updatedAt} lets screening notice that the post changed while the AI
 * check was running.
 */
public record JobContent(
        UUID id,
        UUID employerId,
        String titleBn,
        String titleEn,
        String descriptionBn,
        String descriptionEn,
        Integer wageMin,
        Integer wageMax,
        WagePeriod wagePeriod,
        String hours,
        int openings,
        String areaName,
        JobStatus status,
        String statusReason,
        Instant publishedAt,
        Instant updatedAt) {

    /** All the free text of the post in one string, for the pattern checks. A text copied into both languages counts once. */
    public String allText() {
        StringBuilder text = new StringBuilder();
        for (String part : new String[] {titleBn, titleEn, descriptionBn, descriptionEn, areaName}) {
            if (part != null && !part.isBlank() && text.indexOf(part) < 0) text.append(part).append('\n');
        }
        return text.toString();
    }
}
