package app.kaaj.matching.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.DocumentCode;
import org.springframework.stereotype.Component;

/**
 * Model: the match engine's score for one job seeker and one post, 0 to 1, with the reasons for it and the gaps
 * (context file §10.5). The feed ("Jobs for you", M3-1) and the employer's ranked applicants (M3-2) use the same
 * scorer; only the feed filters, the applicant list shows everyone.
 * <pre>
 *   skill 0.30 · similarity 0.20 · distance 0.15 · wage 0.15 · experience 0.08 · availability 0.07 · trust 0.05
 * </pre>
 * <ul>
 *   <li>Skill: the share of the post's skills the person has, and whether they do the same occupation (1), a related
 *       one (0.5: the taxonomy has a skill for both) or another; half each, or only the occupation when the post lists
 *       no skills. Skills are free text, compared by {@link TaxonomyTerms#key}.
 *   <li>Similarity: the cosine similarity of the two vectors, from {@code similarity-floor} (0) to
 *       {@code similarity-ceiling} (1); 0.5 for everyone when either side has no vector yet.
 *   <li>Distance: 1 within half the travel radius, falling to 0 at the radius; 1 for remote work; 0.5 without a home
 *       area (the spec's "unknown is close" would put people without a home area above near ones).
 *   <li>Wage: offered against expected, both monthly: 0 at 70% or less, 1 at 100% or more; 0.4 if either is missing.
 *   <li>Experience: years divided by the years asked, capped at 1; 1 when none are asked.
 *   <li>Availability: 1 when the shift suits (the same one, or flexible on either side, or no preference), else 0.3.
 *   <li>Trust: half the employer's verification (M1-3), half their trust score (M3-6). It orders and never filters.
 * </ul>
 * Gender, religion, age and disability are never features: the profile doesn't even hold them.
 */
@Component
class MatchScorer {
    static final double SKILL = 0.30, SIMILARITY = 0.20, DISTANCE = 0.15, WAGE = 0.15, EXPERIENCE = 0.08,
            AVAILABILITY = 0.07, TRUST = 0.05;

    /** Why a post suits a person: the frontend turns each code and its values into words. */
    enum ReasonCode {
        LICENCE_OK, CERTIFICATE_OK, SKILLS_MATCH, OCCUPATION_MATCH, SIMILAR_WORK, NEAR_HOME, WAGE_OK, EXPERIENCE_OK,
        SHIFT_OK, VERIFIED_EMPLOYER
    }

    /** What a person lacks for a post (M3-2 shows them to the employer as chips). */
    enum GapCode {
        MISSING_DOCUMENT, MISSING_SKILL, LESS_EXPERIENCE, BEYOND_RADIUS, NO_HOME_AREA, WAGE_ABOVE_OFFER, SHIFT_MISMATCH
    }

    record Reason(ReasonCode code, Map<String, Object> values) {}

    record Gap(GapCode code, Map<String, Object> values) {}

    record Features(double skill, double similarity, double distance, double wage, double experience,
                    double availability, double trust) {

        double weighted() {
            return SKILL * skill + SIMILARITY * similarity + DISTANCE * distance + WAGE * wage
                    + EXPERIENCE * experience + AVAILABILITY * availability + TRUST * trust;
        }
    }

    /**
     * The result. {@code reasons} are sorted by how much they add to the score, the biggest first; {@code gaps} come
     * documents first; {@code matchedSkills} are the post's skills the person has, as the post words them;
     * {@code documentsMet} says whether their verified documents meet all the post asks for.
     */
    record Match(double score, Features features, List<Reason> reasons, List<Gap> gaps, List<String> matchedSkills,
                 boolean documentsMet) {}

    private final TaxonomyTerms terms;
    private final MatchSettings settings;

    MatchScorer(TaxonomyTerms terms, MatchSettings settings) {
        this.terms = terms;
        this.settings = settings;
    }

    /**
     * @param distanceKm from the person's home to the post; null without a home area (ignored for remote posts)
     * @param similarity the cosine similarity of their vectors; null when either has none
     */
    Match score(MatchFacts.Seeker me, MatchFacts.Job job, Double distanceKm, Double similarity) {
        // Skills and occupation
        double occupationFit = terms.occupationFit(me.occupations(), job.occupation());
        Set<String> asked = new LinkedHashSet<>();
        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String skill : job.skills()) {
            if (skill == null || skill.isBlank() || !seen.add(terms.key(skill))) continue;
            asked.add(skill.strip());
            if (me.skillKeys().contains(terms.key(skill))) matched.add(skill.strip());
            else missing.add(skill.strip());
        }
        double skill = asked.isEmpty() ? occupationFit
                : 0.5 * matched.size() / asked.size() + 0.5 * occupationFit;

        // Documents (a hard filter in the feed, a gap for the employer)
        List<DocumentCode> unmet = job.requiredDocuments().stream()
                .filter(required -> !DocumentCode.anySatisfies(me.documents(), required)).toList();

        Features f = new Features(
                skill,
                similarityFit(similarity),
                distanceFit(job.remote(), distanceKm, me.radiusKm()),
                wageFit(job.offeredMonthly(), me.expectedMonthly()),
                experienceFit(me.experienceYears(), job.minExperienceYears()),
                availabilityFit(me.shifts(), job.shift()),
                trustFit(job.employerVerified(), job.employerTrust()));

        return new Match(f.weighted(), f, reasons(me, job, f, distanceKm, occupationFit, asked.size(), matched, unmet),
                gaps(me, job, f, distanceKm, missing, unmet), List.copyOf(matched), unmet.isEmpty());
    }

    // ---------------------------------------------------------------- the features

    double similarityFit(Double similarity) {
        if (similarity == null) return 0.5;
        double span = settings.similarityCeiling() - settings.similarityFloor();
        return Math.clamp((similarity - settings.similarityFloor()) / span, 0.0, 1.0);
    }

    static double distanceFit(boolean remote, Double km, int radiusKm) {
        if (remote) return 1.0;
        if (km == null) return 0.5;
        if (km <= radiusKm / 2.0) return 1.0;
        return Math.max(0.0, 2.0 - 2.0 * km / radiusKm);
    }

    static double wageFit(Integer offeredMonthly, Integer expectedMonthly) {
        if (offeredMonthly == null || expectedMonthly == null || expectedMonthly <= 0) return 0.4;
        double ratio = (double) offeredMonthly / expectedMonthly;
        return Math.clamp((ratio - 0.7) / 0.3, 0.0, 1.0);
    }

    static double experienceFit(int years, Integer asked) {
        return asked == null || asked <= 0 ? 1.0 : Math.min(1.0, (double) years / asked);
    }

    static double availabilityFit(Set<WorkShift> wanted, WorkShift offered) {
        if (wanted.isEmpty() || offered == null) return 1.0;
        boolean fits = wanted.contains(offered) || wanted.contains(WorkShift.FLEXIBLE) || offered == WorkShift.FLEXIBLE;
        return fits ? 1.0 : 0.3;
    }

    static double trustFit(boolean verified, double trustScore) {
        return 0.5 * (verified ? 1.0 : 0.0) + 0.5 * Math.clamp(trustScore, 0.0, 1.0);
    }

    // ---------------------------------------------------------------- reasons and gaps

    private List<Reason> reasons(MatchFacts.Seeker me, MatchFacts.Job job, Features f, Double km, double occupationFit,
                                 int askedSkills, List<String> matched, List<DocumentCode> unmet) {
        record Scored(Reason reason, double weight) {}
        List<Scored> found = new ArrayList<>();
        if (!job.requiredDocuments().isEmpty() && unmet.isEmpty()) {
            boolean licence = job.requiredDocuments().stream().anyMatch(DocumentCode::isLicence);
            // The decisive fact for a driving job: first
            found.add(new Scored(reason(licence ? ReasonCode.LICENCE_OK : ReasonCode.CERTIFICATE_OK), SKILL + 0.01));
        }
        if (askedSkills > 0 && !matched.isEmpty()) {
            found.add(new Scored(reason(ReasonCode.SKILLS_MATCH, "matched", matched.size(), "asked", askedSkills),
                    SKILL * f.skill()));
        }
        if (occupationFit >= 1.0) {
            found.add(new Scored(reason(ReasonCode.OCCUPATION_MATCH), SKILL * 0.5 * occupationFit));
        }
        if (f.similarity() >= 0.6) found.add(new Scored(reason(ReasonCode.SIMILAR_WORK), SIMILARITY * f.similarity()));
        if (!job.remote() && km != null && f.distance() >= 0.5) {
            found.add(new Scored(reason(ReasonCode.NEAR_HOME, "km", roundKm(km)), DISTANCE * f.distance()));
        }
        if (job.offeredMonthly() != null && me.expectedMonthly() != null && f.wage() >= 1.0) {
            found.add(new Scored(reason(ReasonCode.WAGE_OK), WAGE * f.wage()));
        }
        if (job.minExperienceYears() != null && job.minExperienceYears() > 0
                && me.experienceYears() >= job.minExperienceYears()) {
            found.add(new Scored(reason(ReasonCode.EXPERIENCE_OK, "years", me.experienceYears(), "asked",
                    job.minExperienceYears()), EXPERIENCE * f.experience()));
        }
        if (job.shift() != null && me.shifts().contains(job.shift())) {
            found.add(new Scored(reason(ReasonCode.SHIFT_OK, "shift", job.shift().name()), AVAILABILITY));
        }
        if (job.employerVerified()) found.add(new Scored(reason(ReasonCode.VERIFIED_EMPLOYER), TRUST * f.trust()));
        return found.stream().sorted(Comparator.comparingDouble(Scored::weight).reversed()).map(Scored::reason).toList();
    }

    private static List<Gap> gaps(MatchFacts.Seeker me, MatchFacts.Job job, Features f, Double km,
                                  List<String> missingSkills, List<DocumentCode> unmet) {
        List<Gap> gaps = new ArrayList<>();
        for (DocumentCode code : unmet) gaps.add(gap(GapCode.MISSING_DOCUMENT, "document", code.value()));
        for (String skill : missingSkills) gaps.add(gap(GapCode.MISSING_SKILL, "skill", skill));
        if (job.minExperienceYears() != null && me.experienceYears() < job.minExperienceYears()) {
            gaps.add(gap(GapCode.LESS_EXPERIENCE, "years", me.experienceYears(), "asked", job.minExperienceYears()));
        }
        if (!job.remote() && km != null && km > me.radiusKm()) {
            gaps.add(gap(GapCode.BEYOND_RADIUS, "km", roundKm(km), "radius", me.radiusKm()));
        }
        if (!job.remote() && km == null) gaps.add(gap(GapCode.NO_HOME_AREA));
        if (job.offeredMonthly() != null && me.expectedMonthly() != null && me.expectedMonthly() > job.offeredMonthly()) {
            gaps.add(gap(GapCode.WAGE_ABOVE_OFFER, "expected", me.expectedMonthly(), "offered", job.offeredMonthly()));
        }
        if (f.availability() < 1.0) gaps.add(gap(GapCode.SHIFT_MISMATCH, "shift", job.shift().name()));
        return List.copyOf(gaps);
    }

    /** Whole km from 10 km on, one decimal below. */
    static double roundKm(double km) {
        return km >= 10 ? Math.round(km) : Math.round(km * 10) / 10.0;
    }

    private static Reason reason(ReasonCode code, Object... pairs) {
        return new Reason(code, values(pairs));
    }

    private static Gap gap(GapCode code, Object... pairs) {
        return new Gap(code, values(pairs));
    }

    private static Map<String, Object> values(Object... pairs) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) values.put((String) pairs[i], pairs[i + 1]);
        return values;
    }
}
