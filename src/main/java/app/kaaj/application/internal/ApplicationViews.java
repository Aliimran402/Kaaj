package app.kaaj.application.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.DocumentType;
import app.kaaj.job.JobStatus;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.DocumentCode;

/** View: the JSON the application module sends. Controllers turn the model into these records and nothing else. */
final class ApplicationViews {
    private ApplicationViews() {}

    /**
     * One entry of the timeline; {@code note} is what the employer wrote with the change, or null. {@code interview} is
     * set on an INTERVIEWED step (M3-2), null otherwise.
     */
    record StepView(ApplicationStatus status, Instant at, String note, InterviewView interview) {
        static List<StepView> of(JobApplication application) {
            return application.getSteps().stream()
                    .map(s -> new StepView(s.getStatus(), s.getAt(), s.getNote(), InterviewView.of(s.getInterview())))
                    .toList();
        }
    }

    /** When and where the interview is: the day, the time in Bangladesh ("10:30") and the place. */
    record InterviewView(LocalDate date, String time, String place) {
        private static final DateTimeFormatter HOURS_MINUTES = DateTimeFormatter.ofPattern("HH:mm");

        static InterviewView of(Interview interview) {
            if (interview == null) return null;
            return new InterviewView(interview.date(), interview.time().format(HOURS_MINUTES), interview.place());
        }
    }

    /** "My jobs" (M3-2): how many applied to the post (not counting withdrawals), and how many aren't opened yet. */
    record JobCountView(UUID jobId, long applicants, long unopened) {
        static JobCountView of(ApplicantService.JobCount count) {
            return new JobCountView(count.jobId(), count.applicants(), count.unopened());
        }
    }

    /** Whether job seekers can still apply: OPEN, PAUSED (paused or under review) or CLOSED (closed, expired, blocked). */
    enum JobState { OPEN, PAUSED, CLOSED }

    /**
     * The post as "My applications" shows it. Never the employer's contact details. {@code viewable}: its public page
     * can be opened (live, paused or closed; not while held for review or after it was blocked).
     */
    record JobBrief(UUID id, String titleBn, String titleEn, UUID employerId, String employerName, boolean employerVerified,
                    String areaName, boolean remote, Integer wageMin, Integer wageMax, WagePeriod wagePeriod,
                    JobState state, boolean viewable) {

        static JobBrief of(JobSummary job, Instant now) {
            if (job == null) return null;
            JobState state = job.openForApplications(now) ? JobState.OPEN
                    : job.status() == JobStatus.PAUSED || job.status() == JobStatus.IN_REVIEW ? JobState.PAUSED
                    : JobState.CLOSED;
            return new JobBrief(job.id(), job.titleBn(), job.titleEn(), job.employerId(), job.employerName(), job.employerVerified(),
                    job.areaName(), job.remote(), job.wageMin(), job.wageMax(), job.wagePeriod(), state,
                    job.publicPage());
        }
    }

    /** One of the job seeker's applications, with its timeline and what they can do with it. */
    record MyApplicationView(UUID id, ApplicationStatus status, Instant appliedAt, Instant updatedAt,
                             List<StepView> steps, JobBrief job, boolean canWithdraw, boolean canApplyAgain) {

        static MyApplicationView of(JobApplication application, JobSummary job) {
            JobBrief brief = JobBrief.of(job, Instant.now());
            boolean open = brief != null && brief.state() == JobState.OPEN;
            return new MyApplicationView(application.getId(), application.getStatus(), application.getAppliedAt(),
                    application.getUpdatedAt(), StepView.of(application), brief, application.getStatus().active(),
                    application.getStatus() == ApplicationStatus.WITHDRAWN && open);
        }
    }

    /** What an employer sees of an applicant's profile. The phone number is only in {@link ApplicantDetailView}. */
    record ApplicantBrief(UUID userId, String fullName, boolean hasPhoto, String primaryOccupation,
                          List<String> otherOccupations, List<String> skills, Integer experienceYears,
                          EducationLevel educationLevel, Set<Language> languages, String homeArea, String preferredArea,
                          Integer expectedWageMin, Integer expectedWageMax, WagePeriod wagePeriod, JobType jobType,
                          Set<WorkShift> shifts, boolean openToWork, int completeness) {

        static ApplicantBrief of(SeekerSummary p) {
            if (p == null) return null;
            return new ApplicantBrief(p.ownerId(), p.fullName(), p.hasPhoto(), p.primaryOccupation(),
                    p.otherOccupations(), p.skills(), p.experienceYears(), p.educationLevel(), p.languages(),
                    p.homeArea(), p.preferredArea(), p.expectedWageMin(), p.expectedWageMax(), p.wagePeriod(),
                    p.jobType(), p.shifts(), p.openToWork(), p.completeness());
        }
    }

    /** A "Verified skill" badge, the same shape as the credential module's own BadgeView. */
    record BadgeView(UUID documentId, DocumentType type, List<String> codes, String category, LocalDate expiresOn) {
        static List<BadgeView> of(List<CredentialBadge> badges) {
            return badges.stream().map(b -> new BadgeView(b.documentId(), b.type(),
                    b.codes().stream().map(DocumentCode::value).toList(), b.category(), b.expiresOn())).toList();
        }
    }

    /** One applicant in a post's list. */
    record ApplicantView(UUID id, ApplicationStatus status, Instant appliedAt, Instant updatedAt,
                         ApplicantBrief applicant, List<BadgeView> badges) {

        static ApplicantView of(ApplicantService.Applicant a) {
            JobApplication application = a.application();
            return new ApplicantView(application.getId(), application.getStatus(), application.getAppliedAt(),
                    application.getUpdatedAt(), ApplicantBrief.of(a.profile()), BadgeView.of(a.badges()));
        }
    }

    /**
     * One opened application: the applicant with their phone number (null once withdrawn), the timeline, and the
     * decisions the employer can make now.
     */
    record ApplicantDetailView(UUID id, UUID jobId, String jobTitleBn, String jobTitleEn, ApplicationStatus status,
                               Instant appliedAt, Instant updatedAt, ApplicantBrief applicant, List<BadgeView> badges,
                               String phone, List<StepView> steps, List<ApplicationStatus> allowedDecisions) {

        static ApplicantDetailView of(ApplicantService.Applicant a) {
            JobApplication application = a.application();
            ApplicationStatus status = application.getStatus();
            List<ApplicationStatus> allowed = Arrays.stream(ApplicationStatus.values())
                    .filter(ApplicationStatus.EMPLOYER_DECISIONS::contains)
                    .filter(status::employerCanMoveTo)
                    .toList();
            return new ApplicantDetailView(application.getId(), a.job().id(), a.job().titleBn(), a.job().titleEn(),
                    status, application.getAppliedAt(), application.getUpdatedAt(), ApplicantBrief.of(a.profile()),
                    BadgeView.of(a.badges()), a.phone(), StepView.of(application), allowed);
        }
    }
}
