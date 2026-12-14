package app.kaaj.job;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;

/**
 * What other modules (search M2-1, applying M2-2, matching M3-1) may know about a job post. It has no contact details:
 * job seekers reach the employer only through Kaaj. {@code occupation} is a Taxonomy code, {@code requiredDocuments}
 * are DocumentCodes, and {@code wageMonthlyMax} is the highest wage as a monthly amount. {@code deadline} is the last
 * day to apply that the employer chose (Bangladesh time), or null; either way the post closes at {@code expiresAt}.
 */
public record JobSummary(
        UUID id,
        UUID employerId,
        String employerName,
        boolean employerVerified,
        String titleBn,
        String titleEn,
        String occupation,
        JobType jobType,
        WorkShift shift,
        String hours,
        int openings,
        Integer wageMin,
        Integer wageMax,
        WagePeriod wagePeriod,
        Integer wageMonthlyMax,
        String areaName,
        boolean remote,
        Double latitude,
        Double longitude,
        Integer minExperienceYears,
        List<String> skills,
        List<String> requiredDocuments,
        JobStatus status,
        Instant publishedAt,
        Instant expiresAt,
        LocalDate deadline) {

    /** Job seekers can apply only to a published post whose time isn't over (even before the hourly job closes it). */
    public boolean openForApplications(Instant now) {
        return status == JobStatus.PUBLISHED && expiresAt != null && expiresAt.isAfter(now);
    }

    /**
     * The public job page ({@code /jobs/{id}}) shows the post: it was published once and is now live, paused or closed.
     * A post held for review or blocked isn't shown (404), so links to it are left out.
     */
    public boolean publicPage() {
        return publishedAt != null
                && (status == JobStatus.PUBLISHED || status == JobStatus.PAUSED || status == JobStatus.CLOSED);
    }
}
