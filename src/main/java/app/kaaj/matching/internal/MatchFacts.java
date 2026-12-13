package app.kaaj.matching.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.job.JobSummary;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.DocumentCode;

/** Model: what the scorer knows about the two sides of a match, built from the other modules' public records. */
final class MatchFacts {
    private MatchFacts() {}

    /**
     * A job seeker. {@code occupations} has the primary one first; {@code skillKeys} are {@link TaxonomyTerms#key}s;
     * {@code expectedMonthly} is the lowest wage they expect, as a monthly amount; {@code documents} are the codes of
     * their verified documents (M1-1).
     */
    record Seeker(UUID userId, List<String> occupations, Set<String> skillKeys, int experienceYears,
                  Integer expectedMonthly, Set<WorkShift> shifts, JobType jobType, List<DocumentCode> documents,
                  Double homeLatitude, Double homeLongitude, int radiusKm, Instant profileCreatedAt) {

        boolean hasHome() {
            return homeLatitude != null && homeLongitude != null;
        }

        static Seeker of(SeekerSummary profile, Collection<DocumentCode> documents, int radiusKm, TaxonomyTerms terms) {
            Set<String> keys = new LinkedHashSet<>();
            for (String skill : profile.skills()) {
                if (skill != null && !skill.isBlank()) keys.add(terms.key(skill));
            }
            Integer expected = profile.expectedWageMin() != null ? profile.expectedWageMin() : profile.expectedWageMax();
            Integer expectedMonthly = expected == null || profile.wagePeriod() == null
                    ? null : profile.wagePeriod().monthly(expected);
            return new Seeker(profile.ownerId(), profile.occupations(), Set.copyOf(keys),
                    profile.experienceYears() == null ? 0 : profile.experienceYears(), expectedMonthly,
                    Set.copyOf(profile.shifts()), profile.jobType(), List.copyOf(documents), profile.homeLatitude(),
                    profile.homeLongitude(), radiusKm, profile.createdAt());
        }
    }

    /**
     * A post. {@code skills} are as the employer wrote them; {@code offeredMonthly} is the highest wage as a monthly
     * amount; {@code employerTrust} is the employer's trust score, 0 to 1 (M3-6).
     */
    record Job(UUID jobId, UUID employerId, String occupation, List<String> skills, Integer minExperienceYears,
               List<DocumentCode> requiredDocuments, Integer offeredMonthly, WorkShift shift, JobType jobType,
               boolean remote, Double latitude, Double longitude, boolean employerVerified, double employerTrust,
               Instant publishedAt) {

        static Job of(JobSummary job, double employerTrust) {
            return new Job(job.id(), job.employerId(), job.occupation(), job.skills(), job.minExperienceYears(),
                    documents(job.requiredDocuments()), job.wageMonthlyMax(), job.shift(), job.jobType(), job.remote(),
                    job.latitude(), job.longitude(), job.employerVerified(), employerTrust, job.publishedAt());
        }
    }

    /** The codes a post asks for; one the code format doesn't know is left out (posts are checked when saved). */
    static List<DocumentCode> documents(Collection<String> codes) {
        return codes.stream().flatMap(code -> DocumentCode.parse(code).stream()).toList();
    }

    /** The distance in km between two points on Earth (haversine), or null when either is missing. */
    static Double distanceKm(Double lat1, Double lng1, Double lat2, Double lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) return null;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371.0088 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
