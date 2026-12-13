package app.kaaj.matching.internal;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import app.kaaj.application.Hiring;
import app.kaaj.credential.CredentialBadges;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.ApiException;
import org.springframework.stereotype.Service;

/**
 * Model: "Jobs for you" (M3-1), the job seeker's live posts ranked by the match engine (context file §10.5):
 * <ol>
 *   <li>Hard filters ({@link Candidates}): live, within the travel radius or remote, not applied to; then the post's
 *       required documents must be among the person's verified ones (M1-1).
 *   <li>Retrieval: the 300 posts most similar to the profile (pgvector).
 *   <li>Scoring ({@link MatchScorer}), then re-ranking ({@link Ranking}): new posts and verified documents get a boost,
 *       and one employer has at most three of the top ten.
 *   <li>Explanation: the reasons, biggest first; the card shows three.
 * </ol>
 * The ranking keeps its best {@link #DEPTH} posts for {@link FeedCache#TTL}, and the pages walk through them.
 * Without a profile there is no feed, and the answer says what to add.
 */
@Service
class Feed {
    static final int PAGE_SIZE = 20;
    /** Posts kept from one ranking: five pages. */
    static final int DEPTH = 100;
    /** Posts the SQL hands to the scorer. */
    static final int CANDIDATES = 300;
    /** The top places where one employer's posts are capped. */
    static final int TOP = 10;

    /** What the profile lacks for good matches; PROFILE means there is none yet. */
    enum Missing { PROFILE, HOME_AREA, SKILLS, EXPECTED_WAGE, SHIFTS }

    /** One ranked post: its card, the score shown (0 to 1) and every reason, biggest first. */
    record Item(JobSearch.Card card, double score, List<MatchScorer.Reason> reasons) {}

    /**
     * One page. {@code ready} is false without a profile; {@code personalised} is false while the profile has no vector
     * (just saved, or no API key): the order then comes from the facts alone. {@code needDocuments} counts the posts
     * left out because they ask for a document the person hasn't verified.
     */
    record Page(List<Item> items, String nextCursor, boolean ready, boolean personalised, int radiusKm, Origin origin,
                List<Missing> missing, int needDocuments) {}

    private final SeekerDirectory seekers;
    private final CredentialBadges badges;
    private final Hiring hiring;
    private final Candidates candidates;
    private final MatchScorer scorer;
    private final MatchPreferences preferences;
    private final MatchSettings settings;
    private final TaxonomyTerms terms;
    private final Embedder embedder;
    private final EmbeddingStore store;
    private final FeedCache cache;

    Feed(SeekerDirectory seekers, CredentialBadges badges, Hiring hiring, Candidates candidates, MatchScorer scorer,
         MatchPreferences preferences, MatchSettings settings, TaxonomyTerms terms, Embedder embedder,
         EmbeddingStore store, FeedCache cache) {
        this.seekers = seekers;
        this.badges = badges;
        this.hiring = hiring;
        this.candidates = candidates;
        this.scorer = scorer;
        this.preferences = preferences;
        this.settings = settings;
        this.terms = terms;
        this.embedder = embedder;
        this.store = store;
        this.cache = cache;
    }

    /** A page of the signed-in job seeker's feed; {@code cursor} is null for the first page. */
    Page page(UUID userId, String cursor) {
        int radius = preferences.radiusOf(userId);
        Optional<SeekerSummary> found = seekers.findByOwner(userId);
        if (found.isEmpty()) return new Page(List.of(), null, false, false, radius, null, List.of(Missing.PROFILE), 0);
        SeekerSummary profile = found.get();
        Origin home = profile.homeLatitude() == null || profile.homeLongitude() == null ? null
                : Origin.home(profile.homeLatitude(), profile.homeLongitude(), profile.homeArea());
        Instant now = Instant.now();

        PageCursor after = cursor == null || cursor.isBlank() ? null : PageCursor.decode(cursor);
        FeedCache.Snapshot snapshot = after == null ? null : cache.get(userId, after.snapshot(), now);
        if (snapshot == null) {
            snapshot = rank(userId, profile, home, radius, now);
            cache.put(userId, snapshot);
        }
        List<Item> items = snapshot.items();
        int from = after == null ? 0 : Math.min(after.offset(), items.size());
        int to = Math.min(from + PAGE_SIZE, items.size());
        String next = to < items.size() ? new PageCursor(snapshot.id(), to).encode() : null;
        return new Page(items.subList(from, to), next, true, snapshot.personalised(), radius, home, missing(profile),
                snapshot.needDocuments());
    }

    /** Sets how far the job seeker will travel (1 to 100 km); the next page ranks again. */
    int setRadius(UUID userId, int km) {
        if (km < 1 || km > MatchSettings.MAX_RADIUS_KM) {
            throw ApiException.badRequest("matching.radius.invalid", MatchSettings.MAX_RADIUS_KM);
        }
        preferences.setRadius(userId, km);
        cache.forget(userId);
        return km;
    }

    private FeedCache.Snapshot rank(UUID userId, SeekerSummary profile, Origin home, int radius, Instant now) {
        MatchFacts.Seeker me = MatchFacts.Seeker.of(profile, Embeddings.codes(badges.of(userId)), radius, terms);
        Set<UUID> applied = hiring.jobsAppliedTo(userId);
        record Ranked(Item item, double total) {}
        List<Ranked> ranked = new ArrayList<>();
        int needDocuments = 0;
        for (Candidates.Candidate candidate : candidates.forSeeker(userId, home, radius, applied, embedder.model(), now,
                CANDIDATES)) {
            MatchFacts.Job job = candidate.facts();
            MatchScorer.Match match = scorer.score(me, job, candidate.distanceKm(), candidate.similarity());
            if (!match.documentsMet()) {
                needDocuments++;
                continue;
            }
            double total = match.score() + Ranking.newBoost(job.publishedAt(), now, settings)
                    + Ranking.verifiedBoost(me, job, true, settings);
            ranked.add(new Ranked(new Item(candidate.card(), Ranking.shown(total), match.reasons()), total));
        }
        ranked.sort(Comparator.comparingDouble(Ranked::total).reversed()
                .thenComparing(r -> r.item().card().publishedAt(), Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(r -> r.item().card().id()));
        List<Item> items = Ranking.capPerEmployer(ranked.stream().map(Ranked::item).toList(),
                item -> item.card().employerId(), settings.employerCap(), TOP);
        boolean personalised = embedder.enabled() && store.hasProfile(userId, embedder.model());
        String id = HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextLong());
        return new FeedCache.Snapshot(id, now, List.copyOf(items.subList(0, Math.min(DEPTH, items.size()))),
                personalised, needDocuments);
    }

    private static List<Missing> missing(SeekerSummary profile) {
        List<Missing> missing = new ArrayList<>();
        if (profile.homeLatitude() == null || profile.homeLongitude() == null) missing.add(Missing.HOME_AREA);
        if (profile.skills().isEmpty()) missing.add(Missing.SKILLS);
        if (profile.expectedWageMin() == null && profile.expectedWageMax() == null) missing.add(Missing.EXPECTED_WAGE);
        if (profile.shifts().isEmpty()) missing.add(Missing.SHIFTS);
        return List.copyOf(missing);
    }

    /** Where the next page starts in a ranked feed: "snapshot id:offset", base64. */
    record PageCursor(String snapshot, int offset) {
        String encode() {
            String raw = snapshot + ":" + offset;
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }

        static PageCursor decode(String value) {
            try {
                String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
                int colon = raw.indexOf(':');
                int offset = Integer.parseInt(raw.substring(colon + 1));
                if (colon < 1 || offset < 0 || offset > DEPTH) throw new IllegalArgumentException(raw);
                return new PageCursor(raw.substring(0, colon), offset);
            } catch (RuntimeException e) {
                throw ApiException.badRequest("error.bad-cursor");
            }
        }
    }
}
