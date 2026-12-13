package app.kaaj.matching.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.CredentialBadges;
import app.kaaj.employer.EmployerDirectory;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Model: when a post that went live in the last {@link #FRESH} gets its first vector, finds the job seekers it suits:
 * the {@link #NEAREST} nearest profiles by vector (HNSW), then the feed's hard filters (open to work, within their
 * travel radius or remote, the documents it asks for), then a score of at least {@code new-match-threshold}. The best
 * {@code new-matches-per-job} are recorded and announced ({@link MatchNotices}, {@link app.kaaj.matching.NewMatchesFound}).
 */
@Component
class NewMatches {
    private static final Logger log = LoggerFactory.getLogger(NewMatches.class);

    static final Duration FRESH = Duration.ofHours(48);
    static final int NEAREST = 200;

    private final EmbeddingStore store;
    private final Embedder embedder;
    private final SeekerDirectory seekers;
    private final CredentialBadges badges;
    private final EmployerDirectory employers;
    private final MatchPreferences preferences;
    private final MatchScorer scorer;
    private final TaxonomyTerms terms;
    private final MatchSettings settings;
    private final MatchNotices notices;

    NewMatches(EmbeddingStore store, Embedder embedder, SeekerDirectory seekers, CredentialBadges badges,
               EmployerDirectory employers, MatchPreferences preferences, MatchScorer scorer, TaxonomyTerms terms,
               MatchSettings settings, MatchNotices notices) {
        this.store = store;
        this.embedder = embedder;
        this.seekers = seekers;
        this.badges = badges;
        this.employers = employers;
        this.preferences = preferences;
        this.scorer = scorer;
        this.terms = terms;
        this.settings = settings;
        this.notices = notices;
    }

    /** @return the job seekers who will be told */
    List<UUID> announce(JobSummary job, float[] vector, Instant now) {
        if (job.publishedAt() == null || job.publishedAt().isBefore(now.minus(FRESH))) return List.of();
        List<EmbeddingStore.Near> near = store.nearestProfiles(vector, embedder.model(), NEAREST);
        if (near.isEmpty()) return List.of();
        List<UUID> people = near.stream().map(EmbeddingStore.Near::userId).toList();
        Map<UUID, SeekerSummary> profiles = seekers.findAllByOwner(people);
        Map<UUID, List<CredentialBadge>> held = badges.ofAll(people);
        Map<UUID, Integer> radii = preferences.radiiOf(people);
        double trust = employers.findById(job.employerId()).map(e -> (double) e.trustScore()).orElse(0.5);
        MatchFacts.Job facts = MatchFacts.Job.of(job, trust);

        List<MatchNotices.Pick> picks = new ArrayList<>();
        for (EmbeddingStore.Near person : near) {
            SeekerSummary profile = profiles.get(person.userId());
            if (profile == null || !profile.openToWork()) continue;
            MatchFacts.Seeker me = MatchFacts.Seeker.of(profile,
                    Embeddings.codes(held.getOrDefault(person.userId(), List.of())),
                    radii.getOrDefault(person.userId(), settings.defaultRadiusKm()), terms);
            Double km = job.remote() ? null
                    : MatchFacts.distanceKm(me.homeLatitude(), me.homeLongitude(), job.latitude(), job.longitude());
            if (!job.remote() && (km == null || km > me.radiusKm())) continue;
            MatchScorer.Match match = scorer.score(me, facts, km, person.similarity());
            if (!match.documentsMet()) continue;
            double total = match.score() + Ranking.verifiedBoost(me, facts, true, settings);
            if (total >= settings.newMatchThreshold()) picks.add(new MatchNotices.Pick(person.userId(), total));
        }
        picks.sort(Comparator.comparingDouble(MatchNotices.Pick::score).reversed());
        List<MatchNotices.Pick> best = picks.subList(0, Math.min(picks.size(), settings.newMatchesPerJob()));
        List<UUID> told = best.isEmpty() ? List.of()
                : notices.record(job.id(), List.copyOf(best), now, settings.newMatchesPerDay());
        log.info("New post {} suits {} job seekers; {} will be told", job.id(), picks.size(), told.size());
        return told;
    }
}
