package app.kaaj.matching.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.credential.CredentialBadge;
import app.kaaj.credential.CredentialBadges;
import app.kaaj.job.JobContent;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobModeration;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.DocumentCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Model: keeps the vectors current. A profile or a live post is embedded when it has no vector of the current model or
 * when its text ({@link EmbeddingText}) changed; otherwise nothing is sent. Runs outside any database transaction: the
 * listeners and the sweep call it on their own threads, and Gemini may take seconds.
 * <p>
 * When a post gets its first vector, {@link NewMatches} looks for the job seekers it suits.
 */
@Service
class Embeddings {
    private static final Logger log = LoggerFactory.getLogger(Embeddings.class);

    /** What happened to one profile or post. */
    enum Outcome {
        /** A new vector was saved. */
        EMBEDDED,
        /** The text is the same as last time: nothing was sent. */
        UNCHANGED,
        /** Nothing to embed: no key, no profile, or a post that isn't live. */
        SKIPPED,
        /** Gemini didn't answer: the sweep tries again. */
        FAILED
    }

    private final Embedder embedder;
    private final EmbeddingStore store;
    private final EmbeddingText texts;
    private final SeekerDirectory seekers;
    private final CredentialBadges badges;
    private final JobDirectory jobs;
    private final JobModeration moderation;
    private final NewMatches newMatches;
    private final FeedCache feeds;

    Embeddings(Embedder embedder, EmbeddingStore store, EmbeddingText texts, SeekerDirectory seekers,
               CredentialBadges badges, JobDirectory jobs, JobModeration moderation, NewMatches newMatches,
               FeedCache feeds) {
        this.embedder = embedder;
        this.store = store;
        this.texts = texts;
        this.seekers = seekers;
        this.badges = badges;
        this.jobs = jobs;
        this.moderation = moderation;
        this.newMatches = newMatches;
        this.feeds = feeds;
    }

    Outcome refreshProfile(UUID userId) {
        return refreshProfiles(List.of(userId)).getOrDefault(userId, Outcome.SKIPPED);
    }

    Outcome refreshJob(UUID jobId) {
        return refreshJobs(List.of(jobId)).getOrDefault(jobId, Outcome.SKIPPED);
    }

    /** Profiles, embedded together in as few calls as possible. */
    Map<UUID, Outcome> refreshProfiles(List<UUID> userIds) {
        Map<UUID, Outcome> outcomes = new LinkedHashMap<>();
        if (!embedder.enabled() || userIds.isEmpty()) {
            userIds.forEach(id -> outcomes.put(id, Outcome.SKIPPED));
            return outcomes;
        }
        Instant readAt = Instant.now();
        Map<UUID, SeekerSummary> profiles = seekers.findAllByOwner(userIds);
        Map<UUID, List<CredentialBadge>> held = profiles.isEmpty() ? Map.of() : badges.ofAll(profiles.keySet());
        Batch batch = new Batch();
        for (UUID userId : userIds) {
            SeekerSummary profile = profiles.get(userId);
            if (profile == null) {
                outcomes.put(userId, Outcome.SKIPPED);
                continue;
            }
            String text = texts.profile(profile, codes(held.getOrDefault(userId, List.of())));
            String hash = EmbeddingText.hash(text);
            if (current(store.profile(userId), hash)) {
                store.confirmProfile(userId, readAt);
                outcomes.put(userId, Outcome.UNCHANGED);
            } else {
                batch.add(userId, text, hash);
            }
        }
        if (batch.isEmpty()) return outcomes;
        Optional<List<float[]>> vectors = embedder.embed(batch.texts);
        for (int i = 0; i < batch.ids.size(); i++) {
            UUID userId = batch.ids.get(i);
            if (vectors.isEmpty()) {
                outcomes.put(userId, Outcome.FAILED);
                continue;
            }
            boolean saved = store.saveProfile(userId, embedder.model(), batch.hashes.get(i), vectors.get().get(i), readAt);
            outcomes.put(userId, saved ? Outcome.EMBEDDED : Outcome.SKIPPED);
            feeds.forget(userId);
        }
        log.debug("Profiles embedded: {}", outcomes);
        return outcomes;
    }

    /** Live posts, embedded together; a post's first vector looks for new matches. */
    Map<UUID, Outcome> refreshJobs(List<UUID> jobIds) {
        Map<UUID, Outcome> outcomes = new LinkedHashMap<>();
        if (!embedder.enabled() || jobIds.isEmpty()) {
            jobIds.forEach(id -> outcomes.put(id, Outcome.SKIPPED));
            return outcomes;
        }
        Instant readAt = Instant.now();
        Map<UUID, JobSummary> found = jobs.findAllById(jobIds);
        Batch batch = new Batch();
        List<JobSummary> firstTime = new ArrayList<>();
        for (UUID jobId : jobIds) {
            JobSummary job = found.get(jobId);
            if (job == null || !job.openForApplications(readAt)) {
                outcomes.put(jobId, Outcome.SKIPPED);
                continue;
            }
            JobContent content = moderation.content(jobId).orElse(null);
            String text = texts.job(job, content);
            String hash = EmbeddingText.hash(text);
            Optional<EmbeddingStore.Stored> stored = store.job(jobId);
            if (current(stored, hash)) {
                store.confirmJob(jobId, readAt);
                outcomes.put(jobId, Outcome.UNCHANGED);
            } else {
                batch.add(jobId, text, hash);
                if (stored.isEmpty()) firstTime.add(job);
            }
        }
        if (batch.isEmpty()) return outcomes;
        Optional<List<float[]>> vectors = embedder.embed(batch.texts);
        for (int i = 0; i < batch.ids.size(); i++) {
            UUID jobId = batch.ids.get(i);
            if (vectors.isEmpty()) {
                outcomes.put(jobId, Outcome.FAILED);
                continue;
            }
            float[] vector = vectors.get().get(i);
            boolean saved = store.saveJob(jobId, embedder.model(), batch.hashes.get(i), vector, readAt);
            outcomes.put(jobId, saved ? Outcome.EMBEDDED : Outcome.SKIPPED);
            if (saved) {
                firstTime.stream().filter(job -> job.id().equals(jobId)).findFirst()
                        .ifPresent(job -> announce(job, vector));
            }
        }
        log.debug("Posts embedded: {}", outcomes);
        return outcomes;
    }

    private void announce(JobSummary job, float[] vector) {
        try {
            newMatches.announce(job, vector, Instant.now());
        } catch (RuntimeException e) {
            // The vector is saved either way; nobody is told about this post rather than the embedding failing
            log.warn("Couldn't look for new matches for post {}: {}", job.id(), e.toString());
        }
    }

    private boolean current(Optional<EmbeddingStore.Stored> stored, String hash) {
        return stored.isPresent() && stored.get().model().equals(embedder.model())
                && stored.get().textHash().equals(hash);
    }

    static List<DocumentCode> codes(Collection<CredentialBadge> badges) {
        return badges.stream().flatMap(badge -> badge.codes().stream()).distinct().toList();
    }

    /** The texts to send in one call, with what they belong to. */
    private static final class Batch {
        final List<UUID> ids = new ArrayList<>();
        final List<String> texts = new ArrayList<>();
        final List<String> hashes = new ArrayList<>();

        void add(UUID id, String text, String hash) {
            ids.add(id);
            texts.add(text);
            hashes.add(hash);
        }

        boolean isEmpty() {
            return ids.isEmpty();
        }
    }
}
