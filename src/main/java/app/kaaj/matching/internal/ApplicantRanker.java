package app.kaaj.matching.internal;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationSummary;
import app.kaaj.application.Hiring;
import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.CredentialBadges;
import app.kaaj.employer.EmployerDirectory;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.ApiException;
import org.springframework.stereotype.Service;

/**
 * Model: ranked applicants (M3-2). A post's applications come from {@link Hiring} (which answers 404 for another
 * employer's post), and each applicant gets the feed's score, reasons and gaps ({@link MatchScorer}) with no hard
 * filters: everyone appears, and the ranking only sets the order. New profiles get a boost for their first days, as
 * do verified documents that meet the post's requirement. Withdrawn applicants show only that they withdrew, and come
 * last. Scores are worked out when the list opens, so they always follow the latest profiles.
 */
@Service
class ApplicantRanker {
    static final int PAGE_SIZE = 20;

    /** MATCH: the highest score first; APPLIED: the earliest application first, as M2-2 lists them. */
    enum Sort { MATCH, APPLIED }

    /**
     * One applicant. For a withdrawn application, or a job seeker without a profile any more, {@code match} is null and
     * {@code badges} empty; a withdrawn one keeps only the name in {@code profile}'s place ({@code displayName}).
     */
    record Ranked(ApplicationSummary application, String displayName, SeekerSummary profile,
                  List<CredentialBadge> badges, Double score, MatchScorer.Match match) {}

    record Page(UUID jobId, List<Ranked> items, String nextCursor) {}

    private final Hiring hiring;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;
    private final SeekerDirectory seekers;
    private final CredentialBadges badges;
    private final MatchPreferences preferences;
    private final MatchScorer scorer;
    private final TaxonomyTerms terms;
    private final MatchSettings settings;
    private final Embedder embedder;
    private final EmbeddingStore store;

    ApplicantRanker(Hiring hiring, JobDirectory jobs, EmployerDirectory employers, SeekerDirectory seekers,
                    CredentialBadges badges, MatchPreferences preferences, MatchScorer scorer, TaxonomyTerms terms,
                    MatchSettings settings, Embedder embedder, EmbeddingStore store) {
        this.hiring = hiring;
        this.jobs = jobs;
        this.employers = employers;
        this.seekers = seekers;
        this.badges = badges;
        this.preferences = preferences;
        this.scorer = scorer;
        this.terms = terms;
        this.settings = settings;
        this.embedder = embedder;
        this.store = store;
    }

    /** A page of the post's applicants; {@code statuses} empty means all of them. */
    Page rank(UUID employerUserId, UUID jobId, Sort sort, Set<ApplicationStatus> statuses, String cursor) {
        List<ApplicationSummary> applications = hiring.applicationsForJob(employerUserId, jobId).stream()
                .filter(a -> statuses == null || statuses.isEmpty() || statuses.contains(a.status()))
                .toList();
        JobSummary job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("job.not-found"));
        List<Ranked> ranked = new ArrayList<>(score(job, applications));
        Comparator<Ranked> earliest = Comparator.comparing((Ranked r) -> r.application().appliedAt())
                .thenComparing(r -> r.application().id());
        if (sort == Sort.APPLIED) {
            ranked.sort(earliest);
        } else {
            ranked.sort(Comparator.comparing((Ranked r) -> r.match() == null)
                    .thenComparing(r -> r.match() == null ? 0 : -r.score())
                    .thenComparing(earliest));
        }
        int from = cursor == null || cursor.isBlank() ? 0 : Math.min(offset(cursor, sort), ranked.size());
        int to = Math.min(from + PAGE_SIZE, ranked.size());
        String next = to < ranked.size() ? encode(sort, to) : null;
        return new Page(jobId, List.copyOf(ranked.subList(from, to)), next);
    }

    /** One applicant's score, reasons and gaps; 404 unless it is an application to the employer's own post. */
    Ranked one(UUID employerUserId, UUID applicationId) {
        ApplicationSummary application = hiring.applicationForEmployer(employerUserId, applicationId);
        JobSummary job = jobs.findById(application.jobId())
                .orElseThrow(() -> ApiException.notFound("application.not-found"));
        return score(job, List.of(application)).getFirst();
    }

    private List<Ranked> score(JobSummary job, List<ApplicationSummary> applications) {
        if (applications.isEmpty()) return List.of();
        List<UUID> people = applications.stream().map(ApplicationSummary::seekerUserId).distinct().toList();
        Map<UUID, SeekerSummary> profiles = seekers.findAllByOwner(people);
        List<UUID> applying = applications.stream().filter(a -> a.status() != ApplicationStatus.WITHDRAWN)
                .map(ApplicationSummary::seekerUserId).distinct().toList();
        Map<UUID, List<CredentialBadge>> held = applying.isEmpty() ? Map.of() : badges.ofAll(applying);
        Map<UUID, Integer> radii = preferences.radiiOf(applying);
        Map<UUID, Double> similarities = store.similarities(job.id(), applying, embedder.model());
        double trust = employers.findById(job.employerId()).map(e -> (double) e.trustScore()).orElse(0.5);
        MatchFacts.Job facts = MatchFacts.Job.of(job, trust);
        Instant now = Instant.now();

        List<Ranked> ranked = new ArrayList<>(applications.size());
        for (ApplicationSummary application : applications) {
            SeekerSummary profile = profiles.get(application.seekerUserId());
            String name = profile == null ? null : profile.fullName();
            if (application.status() == ApplicationStatus.WITHDRAWN || profile == null) {
                ranked.add(new Ranked(application, name, null, List.of(), null, null));
                continue;
            }
            List<CredentialBadge> theirs = held.getOrDefault(application.seekerUserId(), List.of());
            MatchFacts.Seeker me = MatchFacts.Seeker.of(profile, Embeddings.codes(theirs),
                    radii.getOrDefault(application.seekerUserId(), settings.defaultRadiusKm()), terms);
            Double km = job.remote() ? null
                    : MatchFacts.distanceKm(me.homeLatitude(), me.homeLongitude(), job.latitude(), job.longitude());
            MatchScorer.Match match = scorer.score(me, facts, km, similarities.get(application.seekerUserId()));
            double total = match.score() + Ranking.newBoost(profile.createdAt(), now, settings)
                    + Ranking.verifiedBoost(me, facts, match.documentsMet(), settings);
            ranked.add(new Ranked(application, name, profile, theirs, Ranking.shown(total), match));
        }
        return ranked;
    }

    private static String encode(Sort sort, int offset) {
        String raw = sort.name() + ":" + offset;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static int offset(String cursor, Sort sort) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int colon = raw.indexOf(':');
            if (!raw.substring(0, colon).equals(sort.name())) throw new IllegalArgumentException(raw);
            int offset = Integer.parseInt(raw.substring(colon + 1));
            if (offset < 0) throw new IllegalArgumentException(raw);
            return offset;
        } catch (RuntimeException e) {
            throw ApiException.badRequest("error.bad-cursor");
        }
    }
}
