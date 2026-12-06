package app.kaaj.matching.internal;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * Model: a job a job seeker saved for later (table {@code saved_job}, migration V240): one row per person and post.
 * The list of saved jobs reads the posts themselves with {@link JobSearch#saved}, closed ones included.
 */
@Entity
@Table(name = "saved_job")
class SavedJob implements Persistable<SavedJob.Key> {

    @Embeddable
    record Key(@Column(name = "user_id") UUID userId, @Column(name = "job_id") UUID jobId) implements Serializable {}

    @EmbeddedId private Key id;
    private Instant savedAt;
    @Transient private boolean isNew;

    protected SavedJob() {}

    private SavedJob(Key id, Instant savedAt) {
        this.id = id;
        this.savedAt = savedAt;
        this.isNew = true;
    }

    static SavedJob of(Key id, Instant now) {
        return new SavedJob(id, now);
    }

    @Override public Key getId() { return id; }
    Instant getSavedAt() { return savedAt; }

    /** Saving is always an INSERT: the service checks first that the row isn't there. */
    @Override public boolean isNew() { return isNew; }

    @PostLoad
    @PostPersist
    void markNotNew() { isNew = false; }
}
