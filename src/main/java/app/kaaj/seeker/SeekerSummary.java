package app.kaaj.seeker;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * What other modules may know about a job seeker: enough for search, matching and an applicant list.
 * The phone number is left out on purpose: only an employer the seeker has applied to may see it, and the module that
 * shows it (M2-2 Applicant review) has to check that first.
 *
 * @param completeness 0–100, the profile completeness meter
 * @param createdAt    when the profile was first saved: ranked applicants (M3-2) give new profiles a small boost for
 *                     their first 14 days
 */
public record SeekerSummary(
        UUID id,
        UUID ownerId,
        String fullName,
        boolean hasPhoto,
        String primaryOccupation,
        List<String> otherOccupations,
        List<String> skills,
        Integer experienceYears,
        EducationLevel educationLevel,
        Set<Language> languages,
        String homeArea,
        Double homeLatitude,
        Double homeLongitude,
        String preferredArea,
        Integer expectedWageMin,
        Integer expectedWageMax,
        WagePeriod wagePeriod,
        JobType jobType,
        Set<WorkShift> shifts,
        boolean openToWork,
        int completeness,
        Instant createdAt) {

    /** The primary occupation first, then the others: every occupation code the seeker gave. */
    public List<String> occupations() {
        return Stream.concat(Stream.of(primaryOccupation), otherOccupations.stream()).toList();
    }
}
