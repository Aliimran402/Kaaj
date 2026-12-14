package app.kaaj.matching.internal;

import static app.kaaj.matching.internal.MatchScorer.GapCode.BEYOND_RADIUS;
import static app.kaaj.matching.internal.MatchScorer.GapCode.LESS_EXPERIENCE;
import static app.kaaj.matching.internal.MatchScorer.GapCode.MISSING_DOCUMENT;
import static app.kaaj.matching.internal.MatchScorer.GapCode.MISSING_SKILL;
import static app.kaaj.matching.internal.MatchScorer.GapCode.NO_HOME_AREA;
import static app.kaaj.matching.internal.MatchScorer.GapCode.SHIFT_MISMATCH;
import static app.kaaj.matching.internal.MatchScorer.GapCode.WAGE_ABOVE_OFFER;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.EXPERIENCE_OK;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.CERTIFICATE_OK;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.NEAR_HOME;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.OCCUPATION_MATCH;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.SHIFT_OK;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.SIMILAR_WORK;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.SKILLS_MATCH;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.VERIFIED_EMPLOYER;
import static app.kaaj.matching.internal.MatchScorer.ReasonCode.WAGE_OK;
import static app.kaaj.matching.internal.Personas.codes;
import static app.kaaj.matching.internal.Personas.facts;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.Set;

import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WorkShift;
import org.junit.jupiter.api.Test;

/** The match engine's score, reasons and gaps (context file §10.5), on made-up people. Plain Java. */
class MatchScorerTest {
    final MatchScorer scorer = new MatchScorer(TestTaxonomy.terms(), MatchSettings.defaults());

    @Test
    void rahimFitsThePickupJobWithTheLicenceFirstAmongTheReasons() {
        MatchFacts.Seeker rahim = facts(Personas.rahim(), codes("CERT:pickup-driver"));
        MatchScorer.Match match = scorer.score(rahim, facts(Personas.pickupJob()), 4.1, 0.91);

        assertThat(match.score()).isGreaterThan(0.8);
        assertThat(match.documentsMet()).isTrue();
        assertThat(match.reasons()).extracting(MatchScorer.Reason::code).startsWith(CERTIFICATE_OK, SKILLS_MATCH)
                .contains(OCCUPATION_MATCH, SIMILAR_WORK, NEAR_HOME, WAGE_OK, EXPERIENCE_OK, SHIFT_OK, VERIFIED_EMPLOYER);
        assertThat(match.reasons()).filteredOn(r -> r.code() == SKILLS_MATCH).singleElement()
                .satisfies(r -> assertThat(r.values()).isEqualTo(Map.of("matched", 1, "asked", 2)));
        assertThat(match.reasons()).filteredOn(r -> r.code() == NEAR_HOME).singleElement()
                .satisfies(r -> assertThat(r.values()).isEqualTo(Map.of("km", 4.1)));
        assertThat(match.reasons()).filteredOn(r -> r.code() == EXPERIENCE_OK).singleElement()
                .satisfies(r -> assertThat(r.values()).isEqualTo(Map.of("years", 5, "asked", 2)));
        assertThat(match.matchedSkills()).containsExactly("Light vehicle driving");
        assertThat(match.gaps()).singleElement().satisfies(gap -> {
            assertThat(gap.code()).isEqualTo(MISSING_SKILL);
            assertThat(gap.values()).isEqualTo(Map.of("skill", "Heavy vehicle driving"));
        });

        // A cook's post, just as near and as well paid, scores far lower
        JobSummary cook = Personas.job("cook", "বাবুর্চি", "Cook", List.of("Bangladeshi cooking"), 0, List.of(),
                20_000, WorkShift.DAY, Personas.UTTARA_LAT, Personas.UTTARA_LNG);
        assertThat(scorer.score(rahim, facts(cook), 4.1, 0.76).score()).isLessThan(match.score() - 0.3);
    }

    @Test
    void theFeaturesFollowTheSpec() {
        // Distance: 1 within half the radius, 0 at the radius; remote 1; no home area 0.5
        assertThat(MatchScorer.distanceFit(false, 5.0, 10)).isEqualTo(1.0);
        assertThat(MatchScorer.distanceFit(false, 7.5, 10)).isCloseTo(0.5, within(1e-9));
        assertThat(MatchScorer.distanceFit(false, 10.0, 10)).isEqualTo(0.0);
        assertThat(MatchScorer.distanceFit(false, 25.0, 10)).isEqualTo(0.0);
        assertThat(MatchScorer.distanceFit(true, 25.0, 10)).isEqualTo(1.0);
        assertThat(MatchScorer.distanceFit(false, null, 10)).isEqualTo(0.5);
        // Wage: 0 at 70% or less, 1 at 100% or more, 0.4 when either is missing
        assertThat(MatchScorer.wageFit(14_000, 20_000)).isEqualTo(0.0);
        assertThat(MatchScorer.wageFit(17_000, 20_000)).isCloseTo(0.5, within(1e-9));
        assertThat(MatchScorer.wageFit(20_000, 20_000)).isEqualTo(1.0);
        assertThat(MatchScorer.wageFit(30_000, 20_000)).isEqualTo(1.0);
        assertThat(MatchScorer.wageFit(null, 20_000)).isEqualTo(0.4);
        assertThat(MatchScorer.wageFit(20_000, null)).isEqualTo(0.4);
        // Experience: years / asked, capped at 1; 1 when nothing is asked
        assertThat(MatchScorer.experienceFit(1, 4)).isEqualTo(0.25);
        assertThat(MatchScorer.experienceFit(9, 4)).isEqualTo(1.0);
        assertThat(MatchScorer.experienceFit(0, null)).isEqualTo(1.0);
        // Availability: 1 when the shift suits, otherwise 0.3
        assertThat(MatchScorer.availabilityFit(Set.of(WorkShift.DAY), WorkShift.DAY)).isEqualTo(1.0);
        assertThat(MatchScorer.availabilityFit(Set.of(WorkShift.DAY), WorkShift.NIGHT)).isEqualTo(0.3);
        assertThat(MatchScorer.availabilityFit(Set.of(WorkShift.FLEXIBLE), WorkShift.NIGHT)).isEqualTo(1.0);
        assertThat(MatchScorer.availabilityFit(Set.of(WorkShift.NIGHT), WorkShift.FLEXIBLE)).isEqualTo(1.0);
        assertThat(MatchScorer.availabilityFit(Set.of(), WorkShift.NIGHT)).isEqualTo(1.0);
        // Similarity: from the floor (0) to the ceiling (1); 0.5 without vectors
        assertThat(scorer.similarityFit(0.75)).isEqualTo(0.0);
        assertThat(scorer.similarityFit(0.85)).isCloseTo(0.5, within(1e-9));
        assertThat(scorer.similarityFit(0.99)).isEqualTo(1.0);
        assertThat(scorer.similarityFit(null)).isEqualTo(0.5);
        // Trust: half verification, half the trust score
        assertThat(MatchScorer.trustFit(true, 0.5)).isEqualTo(0.75);
        assertThat(MatchScorer.trustFit(false, 0.5)).isEqualTo(0.25);
        // The weights add up to 1, so a perfect match scores 1
        assertThat(MatchScorer.SKILL + MatchScorer.SIMILARITY + MatchScorer.DISTANCE + MatchScorer.WAGE
                + MatchScorer.EXPERIENCE + MatchScorer.AVAILABILITY + MatchScorer.TRUST).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void skillsMatchAcrossBanglaAndEnglishAndLetterCase() {
        SeekerSummary bangla = Personas.seeker("Karim Mia", "pickup-driver", List.of("হালকা যান চালানো"), 3, null,
                Set.of(), null, null);
        JobSummary job = Personas.job("pickup-driver", "চালক", "Driver", List.of("light VEHICLE   driving", "Forklift"),
                null, List.of(), null, null, null, null);
        MatchScorer.Match match = scorer.score(facts(bangla, List.of()), facts(job), null, null);
        assertThat(match.matchedSkills()).containsExactly("light VEHICLE   driving");
        assertThat(match.gaps()).extracting(MatchScorer.Gap::code).contains(MISSING_SKILL);
        assertThat(match.features().skill()).isCloseTo(0.5 * 0.5 + 0.5 * 1.0, within(1e-9));
    }

    @Test
    void aRelatedOccupationCountsHalfAndAnotherNone() {
        SeekerSummary carDriver = Personas.seeker("Babul", "car-driver", List.of(), 2, null, Set.of(), null, null);
        JobSummary pickup = Personas.job("pickup-driver", "চালক", "Driver", List.of(), null, List.of(), null, null,
                null, null);
        JobSummary sewing = Personas.job("sewing-operator", "অপারেটর", "Operator", List.of(), null, List.of(), null,
                null, null, null);
        assertThat(scorer.score(facts(carDriver, List.of()), facts(pickup), null, null).features().skill()).isEqualTo(0.5);
        assertThat(scorer.score(facts(carDriver, List.of()), facts(sewing), null, null).features().skill()).isEqualTo(0.0);
    }

    @Test
    void privateCertificatesMatchTheRequiredTrade() {
        JobSummary job = Personas.pickupJob();   // asks for CERT:pickup-driver
        SeekerSummary rahim = Personas.rahim();
        MatchScorer.Match heavy = scorer.score(facts(rahim, codes("CERT:pickup-driver")), facts(job), 4.0, null);
        assertThat(heavy.documentsMet()).as("the certificate covers the requested trade").isTrue();
        assertThat(heavy.reasons().getFirst().code()).isEqualTo(CERTIFICATE_OK);

        MatchScorer.Match amateur = scorer.score(facts(rahim, codes("CERT:cook")), facts(job), 4.0, null);
        assertThat(amateur.documentsMet()).as("a different course does not meet this requirement").isFalse();
        assertThat(amateur.reasons()).extracting(MatchScorer.Reason::code).doesNotContain(CERTIFICATE_OK);
        assertThat(amateur.gaps().getFirst()).satisfies(gap -> {
            assertThat(gap.code()).isEqualTo(MISSING_DOCUMENT);
            assertThat(gap.values()).isEqualTo(Map.of("document", "CERT:pickup-driver"));
        });
    }

    @Test
    void theGapsTellTheEmployerWhatIsMissing() {
        SeekerSummary junior = Personas.seeker("Sumon", "pickup-driver", List.of("Light vehicle driving"), 1, 25_000,
                Set.of(WorkShift.NIGHT), Personas.TONGI_LAT, Personas.TONGI_LNG);
        MatchScorer.Match far = scorer.score(facts(junior, codes("CERT:pickup-driver")), facts(Personas.pickupJob()),
                14.6, null);
        assertThat(far.gaps()).extracting(MatchScorer.Gap::code)
                .containsExactly(MISSING_SKILL, LESS_EXPERIENCE, BEYOND_RADIUS, WAGE_ABOVE_OFFER, SHIFT_MISMATCH);
        assertThat(far.gaps()).filteredOn(g -> g.code() == BEYOND_RADIUS).singleElement()
                .satisfies(g -> assertThat(g.values()).isEqualTo(Map.of("km", 15.0, "radius", 10)));
        assertThat(far.gaps()).filteredOn(g -> g.code() == WAGE_ABOVE_OFFER).singleElement()
                .satisfies(g -> assertThat(g.values()).isEqualTo(Map.of("expected", 25_000, "offered", 20_000)));
        assertThat(far.reasons()).extracting(MatchScorer.Reason::code).doesNotContain(NEAR_HOME, WAGE_OK, SHIFT_OK);

        SeekerSummary noHome = Personas.seeker("Jamal", "pickup-driver", List.of(), 3, null, Set.of(), null, null);
        assertThat(scorer.score(facts(noHome, List.of()), facts(Personas.pickupJob()), null, null).gaps())
                .extracting(MatchScorer.Gap::code).contains(NO_HOME_AREA, MISSING_DOCUMENT);
    }

    @Test
    void kilometresAreRoundedForPeople() {
        assertThat(MatchScorer.roundKm(4.14)).isEqualTo(4.1);
        assertThat(MatchScorer.roundKm(0.04)).isEqualTo(0.0);
        assertThat(MatchScorer.roundKm(12.6)).isEqualTo(13.0);
    }
}
