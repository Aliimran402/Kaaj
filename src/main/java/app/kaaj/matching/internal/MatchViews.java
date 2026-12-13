package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.DocumentType;
import app.kaaj.matching.internal.SearchViews.JobCardView;
import app.kaaj.matching.internal.SearchViews.OriginView;
import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.DocumentCode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * View: the JSON of "Jobs for you" (M3-1) and ranked applicants (M3-2). Reasons and gaps are codes with values; the web
 * app turns them into Bangla or English (for example {@code NEAR_HOME {"km": 4}} → "4 km from home").
 */
final class MatchViews {
    private MatchViews() {}

    record ReasonView(MatchScorer.ReasonCode code, Map<String, Object> values) {
        static List<ReasonView> of(List<MatchScorer.Reason> reasons) {
            return reasons.stream().map(r -> new ReasonView(r.code(), r.values())).toList();
        }
    }

    record GapView(MatchScorer.GapCode code, Map<String, Object> values) {
        static List<GapView> of(List<MatchScorer.Gap> gaps) {
            return gaps.stream().map(g -> new GapView(g.code(), g.values())).toList();
        }
    }

    // ---------------------------------------------------------------- M3-1: "Jobs for you"

    /** One post of the feed: its card, the score (0 to 1) and every reason, biggest first (the card shows three). */
    record FeedItemView(JobCardView job, double score, List<ReasonView> reasons) {}

    /**
     * A page of the feed. {@code ready}: the job seeker has a profile; {@code personalised}: the AI similarity is part of
     * the order; {@code missing}: what to add to the profile for better matches; {@code needDocuments}: posts left out
     * because they ask for a document the person hasn't verified; {@code origin}: their home area, null without one.
     */
    record FeedView(List<FeedItemView> items, String nextCursor, boolean ready, boolean personalised, int radiusKm,
                    OriginView origin, List<Feed.Missing> missing, int needDocuments) {

        static FeedView of(Feed.Page page) {
            return new FeedView(
                    page.items().stream().map(item -> new FeedItemView(JobCardView.of(item.card()), item.score(),
                            ReasonView.of(item.reasons()))).toList(),
                    page.nextCursor(), page.ready(), page.personalised(), page.radiusKm(), OriginView.of(page.origin()),
                    page.missing(), page.needDocuments());
        }
    }

    /** {@code PUT /api/v1/seeker/recommendations/radius}: how far the job seeker will travel, 1 to 100 km. */
    record RadiusRequest(@NotNull @Min(1) @Max(MatchSettings.MAX_RADIUS_KM) Integer radiusKm) {}

    record RadiusView(int radiusKm) {}

    // ---------------------------------------------------------------- M3-2: ranked applicants

    /** What an employer sees of an applicant's profile (the same fields as M2-2's list). Never the phone number. */
    record ApplicantProfileView(UUID userId, String fullName, boolean hasPhoto, String primaryOccupation,
                                List<String> otherOccupations, List<String> skills, Integer experienceYears,
                                EducationLevel educationLevel, Set<Language> languages, String homeArea,
                                String preferredArea, Integer expectedWageMin, Integer expectedWageMax,
                                WagePeriod wagePeriod, JobType jobType, Set<WorkShift> shifts, boolean openToWork,
                                int completeness) {

        static ApplicantProfileView of(SeekerSummary p) {
            if (p == null) return null;
            return new ApplicantProfileView(p.ownerId(), p.fullName(), p.hasPhoto(), p.primaryOccupation(),
                    p.otherOccupations(), p.skills(), p.experienceYears(), p.educationLevel(), p.languages(),
                    p.homeArea(), p.preferredArea(), p.expectedWageMin(), p.expectedWageMax(), p.wagePeriod(),
                    p.jobType(), p.shifts(), p.openToWork(), p.completeness());
        }
    }

    /** A "Verified Skill/Licence" badge (M1-1), in the credential module's shape. */
    record BadgeView(UUID documentId, DocumentType type, List<String> codes, String category, LocalDate expiresOn) {
        static List<BadgeView> of(List<CredentialBadge> badges) {
            return badges.stream().map(b -> new BadgeView(b.documentId(), b.type(),
                    b.codes().stream().map(DocumentCode::value).toList(), b.category(), b.expiresOn())).toList();
        }
    }

    /** The score (0 to 1), every reason (biggest first), the gaps, and the post's skills the applicant has. */
    record MatchView(double score, List<ReasonView> reasons, List<GapView> gaps, List<String> matchedSkills) {
        static MatchView of(ApplicantRanker.Ranked ranked) {
            if (ranked.match() == null) return null;
            return new MatchView(ranked.score(), ReasonView.of(ranked.match().reasons()),
                    GapView.of(ranked.match().gaps()), ranked.match().matchedSkills());
        }
    }

    /**
     * One applicant of the ranked list. A withdrawn application has only its status, dates and {@code displayName}:
     * {@code applicant} and {@code match} are null and {@code badges} empty.
     */
    record RankedApplicantView(UUID applicationId, ApplicationStatus status, Instant appliedAt, Instant updatedAt,
                               String displayName, String areaName, ApplicantProfileView applicant,
                               List<BadgeView> badges, MatchView match) {

        static RankedApplicantView of(ApplicantRanker.Ranked r) {
            return new RankedApplicantView(r.application().id(), r.application().status(), r.application().appliedAt(),
                    r.application().updatedAt(), r.displayName(), r.profile() == null ? null : r.profile().homeArea(),
                    ApplicantProfileView.of(r.profile()), BadgeView.of(r.badges()), MatchView.of(r));
        }
    }

    /** A page of a post's ranked applicants, in the shape of the context file's §16 example. */
    record RankedApplicantsView(UUID jobId, ApplicantRanker.Sort sort, List<RankedApplicantView> items,
                                String nextCursor) {

        static RankedApplicantsView of(ApplicantRanker.Page page, ApplicantRanker.Sort sort) {
            return new RankedApplicantsView(page.jobId(), sort,
                    page.items().stream().map(RankedApplicantView::of).toList(), page.nextCursor());
        }
    }

    /** One application's match, for the applicant page; {@code match} is null once withdrawn. */
    record ApplicantMatchView(UUID applicationId, ApplicationStatus status, MatchView match) {
        static ApplicantMatchView of(ApplicantRanker.Ranked r) {
            return new ApplicantMatchView(r.application().id(), r.application().status(), MatchView.of(r));
        }
    }
}
