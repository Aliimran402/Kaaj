package app.kaaj.seeker.internal;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;

/** View: the JSON the seeker module sends. Controllers turn the model into these records and nothing else. */
final class SeekerViews {
    private SeekerViews() {}

    /**
     * The seeker's own profile. {@code photoUrl} changes whenever the photo does, so the browser may cache it.
     * {@code completeness} is 0–100; {@code missing} lists what is still empty, biggest gain first.
     */
    record ProfileView(
            UUID id, String fullName, String phone, String photoUrl,
            String homeArea, Double homeLatitude, Double homeLongitude, Set<Language> languages,
            String primaryOccupation, List<String> otherOccupations, List<String> skills, Integer experienceYears,
            EducationLevel educationLevel, String institution,
            String preferredArea, Integer expectedWageMin, Integer expectedWageMax, WagePeriod wagePeriod,
            JobType jobType, Set<WorkShift> shifts, boolean openToWork,
            List<ExperienceView> experiences,
            int completeness, List<MissingView> missing,
            Instant createdAt, Instant updatedAt) {

        static ProfileView of(SeekerProfile p) {
            String key = p.getPhotoKey();
            String photoUrl = key == null ? null
                    : SeekerProfileController.PATH + "/photo?v=" + Integer.toHexString(key.hashCode());
            return new ProfileView(p.getId(), p.getFullName(), p.getPhone(), photoUrl,
                    p.getHomeArea(), p.getHomeLatitude(), p.getHomeLongitude(), p.getLanguages(),
                    p.getPrimaryOccupation(), p.getOtherOccupations(), p.getSkills(), p.getExperienceYears(),
                    p.getEducationLevel(), p.getInstitution(),
                    p.getPreferredArea(), p.getExpectedWageMin(), p.getExpectedWageMax(), p.getWagePeriod(),
                    p.getJobType(), p.getShifts(), p.isOpenToWork(),
                    p.getExperiences().stream().map(ExperienceView::of).toList(),
                    p.completeness(), p.missing().stream().map(MissingView::of).toList(),
                    p.getCreatedAt(), p.getUpdatedAt());
        }
    }

    /** One job in the work history. Months as "2020-01"; {@code endMonth} null means "works here now". */
    record ExperienceView(String jobTitle, String employerName, String place, String startMonth, String endMonth,
                          boolean current, String description) {

        static ExperienceView of(Experience e) {
            YearMonth end = e.getEnd();
            return new ExperienceView(e.getJobTitle(), e.getEmployerName(), e.getPlace(), e.getStart().toString(),
                    end == null ? null : end.toString(), e.isCurrent(), e.getDescription());
        }
    }

    /** "education", 10: filling in education adds 10 percent. */
    record MissingView(String field, int points) {
        static MissingView of(Completeness.Missing missing) {
            return new MissingView(missing.field(), missing.points());
        }
    }
}
