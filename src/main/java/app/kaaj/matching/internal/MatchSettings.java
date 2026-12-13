package app.kaaj.matching.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Model: the {@code kaaj.matching.*} settings of application.yml, in one place. Tests build their own.
 *
 * @param defaultRadiusKm    how far a job seeker travels until they choose ("Jobs for you", 10 km)
 * @param similarityFloor    the cosine similarity that counts as 0 (Gemini's vectors of unrelated work are near 0.75)
 * @param similarityCeiling  the similarity that counts as 1
 * @param newBoostDays       new posts (feed) and new profiles (applicants) get a boost for this many days
 * @param newBoost           the boost on the first day, falling to 0 at the end
 * @param verifiedBoost      for a job seeker whose verified documents meet the post's requirement (M1-1)
 * @param employerCap        at most this many posts of one employer in the feed's top 10
 * @param newMatchThreshold  the lowest score that tells a job seeker about a new post
 * @param newMatchesPerDay   the most new posts one job seeker hears about in a Bangladesh day
 * @param newMatchesPerJob   the most job seekers one new post is announced to
 */
@Component
record MatchSettings(
        @Value("${kaaj.matching.default-radius-km:10}") int defaultRadiusKm,
        @Value("${kaaj.matching.similarity-floor:0.75}") double similarityFloor,
        @Value("${kaaj.matching.similarity-ceiling:0.95}") double similarityCeiling,
        @Value("${kaaj.matching.new-boost-days:14}") int newBoostDays,
        @Value("${kaaj.matching.new-boost:0.05}") double newBoost,
        @Value("${kaaj.matching.verified-boost:0.05}") double verifiedBoost,
        @Value("${kaaj.matching.employer-cap:3}") int employerCap,
        @Value("${kaaj.matching.new-match-threshold:0.7}") double newMatchThreshold,
        @Value("${kaaj.matching.new-matches-per-day:3}") int newMatchesPerDay,
        @Value("${kaaj.matching.new-matches-per-job:50}") int newMatchesPerJob) {

    static final int MAX_RADIUS_KM = 100;

    /** The defaults of application.yml, for tests. */
    static MatchSettings defaults() {
        return new MatchSettings(10, 0.75, 0.95, 14, 0.05, 0.05, 3, 0.7, 3, 50);
    }
}
