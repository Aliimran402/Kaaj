package app.kaaj.seeker.internal;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Model: the profile completeness meter. Each part of the profile is worth some points (100 in all); the parts that
 * help employers and matching most are worth most. The web app shows the percentage and lists what is missing,
 * biggest gain first ("Education +10%").
 */
enum Completeness {
    PRIMARY_OCCUPATION("primaryOccupation", 14, p -> p.getPrimaryOccupation() != null),
    PHOTO("photo", 10, p -> p.getPhotoKey() != null),
    SKILLS("skills", 10, p -> !p.getSkills().isEmpty()),
    EDUCATION("education", 10, p -> p.getEducationLevel() != null),
    EXPECTED_WAGE("expectedWage", 10, p -> p.getExpectedWageMin() != null || p.getExpectedWageMax() != null),
    FULL_NAME("fullName", 8, p -> p.getFullName() != null),
    PHONE("phone", 8, p -> p.getPhone() != null),
    EXPERIENCE("experienceYears", 8, p -> p.getExperienceYears() != null),
    SHIFTS("shifts", 8, p -> !p.getShifts().isEmpty()),
    HOME_AREA("homeArea", 6, p -> p.getHomeArea() != null),
    PREFERRED_AREA("preferredArea", 6, p -> p.getPreferredArea() != null),
    JOB_TYPE("jobType", 2, p -> p.getJobType() != null);

    /** One part of the profile that is still empty, and how many percent filling it in adds. */
    record Missing(String field, int points) {}

    private final String field;
    private final int points;
    private final Predicate<SeekerProfile> filled;

    Completeness(String field, int points, Predicate<SeekerProfile> filled) {
        this.field = field;
        this.points = points;
        this.filled = filled;
    }

    /** 0–100. */
    static int percent(SeekerProfile profile) {
        return 100 - missing(profile).stream().mapToInt(Missing::points).sum();
    }

    /** What is still missing, biggest gain first (then in the order above). */
    static List<Missing> missing(SeekerProfile profile) {
        return Arrays.stream(values())
                .filter(part -> !part.filled.test(profile))
                .sorted(Comparator.comparingInt((Completeness part) -> part.points).reversed())
                .map(part -> new Missing(part.field, part.points))
                .toList();
    }

    static int totalPoints() {
        return Arrays.stream(values()).mapToInt(part -> part.points).sum();
    }
}
