package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model (data access): the vectors of V310, {@code profile_embedding} and {@code job_embedding}, with
 * {@link JdbcClient}: pgvector's types stay out of JPA. Vectors go to the database in pgvector's text form
 * ({@link Vectors#literal}) and are compared there with cosine distance ({@code <=>}); similarity is 1 − distance.
 * <p>
 * {@code embedded_at} is the moment the text was read, not the moment the vector arrived: a profile or a post that
 * changed while Gemini was answering stays older than its vector, so the sweep looks at it again.
 */
@Component
class EmbeddingStore {

    /** What a stored vector was made from: the model and the hash of the text. */
    record Stored(String model, String textHash) {}

    /** A job seeker near a post, by the similarity of their vectors. */
    record Near(UUID userId, double similarity) {}

    private final JdbcClient jdbc;

    EmbeddingStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Stored> profile(UUID userId) {
        return jdbc.sql("SELECT model, text_hash FROM profile_embedding WHERE user_id = :id").param("id", userId)
                .query((rs, row) -> new Stored(rs.getString("model"), rs.getString("text_hash"))).optional();
    }

    Optional<Stored> job(UUID jobId) {
        return jdbc.sql("SELECT model, text_hash FROM job_embedding WHERE job_id = :id").param("id", jobId)
                .query((rs, row) -> new Stored(rs.getString("model"), rs.getString("text_hash"))).optional();
    }

    /** Whether the job seeker has a vector of this model: without one, "Jobs for you" isn't personalised yet. */
    boolean hasProfile(UUID userId, String model) {
        return jdbc.sql("SELECT count(*) FROM profile_embedding WHERE user_id = :id AND model = :model")
                .param("id", userId).param("model", model).query(Long.class).single() > 0;
    }

    /**
     * Saves a profile's vector, or replaces it. False when the profile was deleted meanwhile (the row it points to is
     * gone).
     */
    boolean saveProfile(UUID userId, String model, String textHash, float[] vector, Instant readAt) {
        try {
            jdbc.sql("""
                    INSERT INTO profile_embedding (user_id, model, text_hash, embedding, embedded_at)
                    VALUES (:id, :model, :hash, CAST(:vector AS halfvec), :at)
                    ON CONFLICT (user_id) DO UPDATE SET model = EXCLUDED.model, text_hash = EXCLUDED.text_hash,
                        embedding = EXCLUDED.embedding, embedded_at = EXCLUDED.embedded_at""")
                    .param("id", userId).param("model", model).param("hash", textHash)
                    .param("vector", Vectors.literal(vector)).param("at", at(readAt))
                    .update();
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }

    /** Saves a post's vector, or replaces it. False when the post was deleted meanwhile. */
    boolean saveJob(UUID jobId, String model, String textHash, float[] vector, Instant readAt) {
        try {
            jdbc.sql("""
                    INSERT INTO job_embedding (job_id, model, text_hash, embedding, embedded_at)
                    VALUES (:id, :model, :hash, CAST(:vector AS halfvec), :at)
                    ON CONFLICT (job_id) DO UPDATE SET model = EXCLUDED.model, text_hash = EXCLUDED.text_hash,
                        embedding = EXCLUDED.embedding, embedded_at = EXCLUDED.embedded_at""")
                    .param("id", jobId).param("model", model).param("hash", textHash)
                    .param("vector", Vectors.literal(vector)).param("at", at(readAt))
                    .update();
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }

    /** The text didn't change: the vector is current as of {@code readAt}. */
    void confirmProfile(UUID userId, Instant readAt) {
        jdbc.sql("UPDATE profile_embedding SET embedded_at = :at WHERE user_id = :id")
                .param("id", userId).param("at", at(readAt)).update();
    }

    void confirmJob(UUID jobId, Instant readAt) {
        jdbc.sql("UPDATE job_embedding SET embedded_at = :at WHERE job_id = :id")
                .param("id", jobId).param("at", at(readAt)).update();
    }

    /** The similarity of a post to each of these job seekers that has a vector of the same model (M3-2). */
    Map<UUID, Double> similarities(UUID jobId, Collection<UUID> userIds, String model) {
        if (userIds.isEmpty()) return Map.of();
        Map<UUID, Double> found = new HashMap<>();
        jdbc.sql("""
                SELECT pe.user_id, 1 - (pe.embedding <=> je.embedding) AS similarity
                FROM job_embedding je
                JOIN profile_embedding pe ON pe.model = je.model
                WHERE je.job_id = :job AND je.model = :model AND pe.user_id IN (:users)""")
                .param("job", jobId).param("model", model).param("users", userIds)
                .query((rs, row) -> found.put(rs.getObject("user_id", UUID.class), rs.getDouble("similarity")))
                .list();
        return found;
    }

    /**
     * The job seekers whose vectors are nearest to a post's, nearest first, through the HNSW index of V310. The
     * index's candidate list is widened to {@code limit} for this query ({@code hnsw.ef_search}, 40 by default), or it
     * would return at most 40.
     */
    @Transactional(readOnly = true)
    public List<Near> nearestProfiles(float[] jobVector, String model, int limit) {
        jdbc.sql("SELECT set_config('hnsw.ef_search', :size, true)")
                .param("size", String.valueOf(Math.clamp(limit, 40, 1000))).query(String.class).single();
        return jdbc.sql("""
                SELECT user_id, 1 - (embedding <=> CAST(:vector AS halfvec)) AS similarity
                FROM profile_embedding
                WHERE model = :model
                ORDER BY embedding <=> CAST(:vector AS halfvec)
                LIMIT :limit""")
                .param("vector", Vectors.literal(jobVector)).param("model", model).param("limit", limit)
                .query((rs, row) -> new Near(rs.getObject("user_id", UUID.class), rs.getDouble("similarity")))
                .list();
    }

    /** Profiles without a current vector: none yet, another model's, or changed since; the latest changes first. */
    List<UUID> staleProfiles(String model, int limit) {
        return jdbc.sql("""
                SELECT p.owner_id
                FROM seeker_profile p
                LEFT JOIN profile_embedding pe ON pe.user_id = p.owner_id
                WHERE pe.user_id IS NULL OR pe.model <> :model OR p.updated_at > pe.embedded_at
                ORDER BY p.updated_at DESC
                LIMIT :limit""")
                .param("model", model).param("limit", limit).query(UUID.class).list();
    }

    /** Live posts without a current vector: none yet, another model's, or changed since; the newest first. */
    List<UUID> staleJobs(String model, Instant now, int limit) {
        return jdbc.sql("""
                SELECT j.id
                FROM job j
                LEFT JOIN job_embedding je ON je.job_id = j.id
                WHERE j.status = 'PUBLISHED' AND j.expires_at > :now
                  AND (je.job_id IS NULL OR je.model <> :model OR j.updated_at > je.embedded_at)
                ORDER BY j.published_at DESC
                LIMIT :limit""")
                .param("model", model).param("now", at(now)).param("limit", limit).query(UUID.class).list();
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
