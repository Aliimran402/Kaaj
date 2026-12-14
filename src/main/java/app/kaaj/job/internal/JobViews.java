package app.kaaj.job.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.employer.EmployerSummary;
import app.kaaj.job.Finding;
import app.kaaj.job.JobStatus;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** View: the JSON shapes of the job API, and how a {@link Job} becomes one. */
final class JobViews {

    private JobViews() {}

    /**
     * The "Post a job" form (POST and PUT). Bean Validation checks each field's size and range; the rules for a post
     * that goes live (wage, description, place, ...) are in {@link JobRules}.
     */
    record JobInput(
            @Size(max = 120) String titleBn,
            @Size(max = 120) String titleEn,
            @Size(max = 4000) String descriptionBn,
            @Size(max = 4000) String descriptionEn,
            @Size(max = 60) String occupation,
            JobType jobType,
            WorkShift shift,
            @Size(max = 11) String hours,
            @Min(1) @Max(JobRules.MAX_OPENINGS) Integer openings,
            @Min(1) @Max(JobRules.MAX_WAGE) Integer wageMin,
            @Min(1) @Max(JobRules.MAX_WAGE) Integer wageMax,
            WagePeriod wagePeriod,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Size(max = 120) String areaName,
            Boolean remote,                     // a Boolean, so a form that leaves it out means "not remote"
            @Min(0) @Max(JobRules.MAX_EXPERIENCE_YEARS) Integer minExperienceYears,
            @Size(max = 20) List<String> skills,
            @Size(max = JobRules.MAX_DOCUMENTS) List<String> requiredDocuments,
            LocalDate deadline) {                // the last day to apply ("2026-12-31"), or null for 30 days

        Job.Details toDetails() {
            return new Job.Details(titleBn, titleEn, descriptionBn, descriptionEn, occupation, jobType, shift, hours,
                    openings, wageMin, wageMax, wagePeriod, latitude, longitude, areaName, Boolean.TRUE.equals(remote),
                    minExperienceYears, skills, requiredDocuments, deadline);
        }
    }

    /** PATCH {@code {"action": "SUBMIT" | "PAUSE" | "RESUME" | "CLOSE" | "REPOST"}}. */
    record ActionRequest(JobService.Action action) {}

    /** PUT .../deadline {@code {"deadline": "2026-12-31"}}; {@code null} removes the date (the post then has 30 days). */
    record DeadlineRequest(LocalDate deadline) {}

    /** The employer on a post: the name and the "Verified" badge. Never the contact phone or email. */
    record EmployerBadge(UUID id, String name, boolean verified) {
        static EmployerBadge of(EmployerSummary employer) {
            return employer == null ? null : new EmployerBadge(employer.id(), employer.name(), employer.verified());
        }
    }

    /** What the web app may offer for a post in its status (the buttons and the "⋯" menu). */
    enum AllowedAction { EDIT, SUBMIT, PAUSE, RESUME, CLOSE, REPOST, DELETE }

    /** One of the employer's own posts. {@code occupation} is a Taxonomy code; the web app shows its name. */
    record JobView(
            UUID id, JobStatus status, String statusReason, boolean awaitingVerification,
            String titleBn, String titleEn, String descriptionBn, String descriptionEn,
            String occupation, JobType jobType, WorkShift shift, String hours, int openings,
            Integer wageMin, Integer wageMax, WagePeriod wagePeriod, Integer wageMonthlyMax,
            Double latitude, Double longitude, String areaName, boolean remote,
            Integer minExperienceYears, List<String> skills, List<String> requiredDocuments,
            LocalDate deadline, Instant publishedAt, Instant expiresAt, Instant closedAt, Instant createdAt,
            Instant updatedAt, UUID repostedFrom, EmployerBadge employer, Set<AllowedAction> allowedActions) {

        static JobView of(Job job, EmployerSummary employer) {
            return new JobView(job.getId(), job.getStatus(), job.getStatusReason(), job.isAwaitingVerification(),
                    job.getTitleBn(), job.getTitleEn(), job.getDescriptionBn(), job.getDescriptionEn(),
                    job.getOccupationCode(), job.getJobType(), job.getShift(), job.getHours(), job.getOpenings(),
                    job.getWageMin(), job.getWageMax(), job.getWagePeriod(), job.getWageMonthlyMax(),
                    job.getLatitude(), job.getLongitude(), job.getAreaName(), job.isRemote(),
                    job.getMinExperienceYears(), job.getSkills(), job.getRequiredDocuments(),
                    job.getDeadline(), job.getPublishedAt(), job.getExpiresAt(), job.getClosedAt(), job.getCreatedAt(),
                    job.getUpdatedAt(), job.getRepostedFrom(), EmployerBadge.of(employer), JobViews.allowedActions(job.getStatus()));
        }
    }

    /**
     * A post as anyone sees it on the public job page: no status, no dates but the publication, the closing date (if the
     * employer chose one) and the moment it closes. {@code state} is OPEN, PAUSED (not taking applications for now) or
     * CLOSED, with {@code closedAt} (the end of its time, or when the employer closed it), so saved and applied-to links
     * keep working after a post closes.
     */
    record PublicJobView(
            UUID id, String titleBn, String titleEn, String descriptionBn, String descriptionEn,
            String occupation, JobType jobType, WorkShift shift, String hours, int openings,
            Integer wageMin, Integer wageMax, WagePeriod wagePeriod,
            Double latitude, Double longitude, String areaName, boolean remote,
            Integer minExperienceYears, List<String> skills, List<String> requiredDocuments,
            LocalDate deadline, Instant publishedAt, Instant expiresAt, EmployerBadge employer,
            Job.PublicState state, Instant closedAt) {

        static PublicJobView of(Job job, Job.PublicState state, EmployerSummary employer) {
            Instant closedAt = state != Job.PublicState.CLOSED ? null
                    : job.getClosedAt() != null ? job.getClosedAt() : job.getExpiresAt();
            return new PublicJobView(job.getId(), job.getTitleBn(), job.getTitleEn(), job.getDescriptionBn(),
                    job.getDescriptionEn(), job.getOccupationCode(), job.getJobType(), job.getShift(), job.getHours(),
                    job.getOpenings(), job.getWageMin(), job.getWageMax(), job.getWagePeriod(), job.getLatitude(),
                    job.getLongitude(), job.getAreaName(), job.isRemote(), job.getMinExperienceYears(), job.getSkills(),
                    job.getRequiredDocuments(), job.getDeadline(), job.getPublishedAt(), job.getExpiresAt(),
                    EmployerBadge.of(employer), state, closedAt);
        }
    }

    /** POST /api/v1/employer/jobs/drafts: one sentence in Bangla, Banglish or English, up to 500 characters (M3-5). */
    record DraftRequest(String text) {}

    /**
     * The job-post assistant's answer (M3-5): a draft for the "Post a job" form in both languages. Nothing is saved: the
     * employer edits the form and submits it, and screening checks the post again.
     *
     * @param source    {@code AI} or {@code TEMPLATE} (no AI, or it failed)
     * @param questions what the post still needs, rule questions first
     * @param findings  the rule checks on the sentence and on the draft
     * @param blocked   the draft asks job seekers for money: it can't be used
     */
    record JobDraftView(
            String source, String titleBn, String titleEn, String descriptionBn, String descriptionEn,
            String occupation, JobType jobType, WorkShift shift, Integer openings,
            Integer wageMin, Integer wageMax, WagePeriod wagePeriod, String hours, String areaName,
            List<SkillName> skills, List<String> requiredDocuments, List<String> benefits,
            List<DraftQuestion> questions, List<Finding> findings, boolean blocked) {}

    /** A Taxonomy skill in both languages; the form keeps the name in the language the employer uses. */
    record SkillName(String en, String bn) {}

    /**
     * A question for the employer. {@code code} is {@code title}, {@code openings}, {@code wage}, {@code hours},
     * {@code overtime}, {@code place}, {@code holiday}, {@code licence} or {@code duties} (the web app words it in
     * either language and offers answers), or {@code ai} with the AI's own question in {@code text}.
     */
    record DraftQuestion(String code, String text) {}

    static Set<AllowedAction> allowedActions(JobStatus status) {
        return switch (status) {
            case DRAFT -> EnumSet.of(AllowedAction.EDIT, AllowedAction.SUBMIT, AllowedAction.DELETE);
            case PUBLISHED -> EnumSet.of(AllowedAction.EDIT, AllowedAction.PAUSE, AllowedAction.CLOSE);
            case PAUSED -> EnumSet.of(AllowedAction.EDIT, AllowedAction.RESUME, AllowedAction.CLOSE);
            case CLOSED -> EnumSet.of(AllowedAction.REPOST);
            case IN_REVIEW, BLOCKED -> EnumSet.noneOf(AllowedAction.class);
        };
    }
}
