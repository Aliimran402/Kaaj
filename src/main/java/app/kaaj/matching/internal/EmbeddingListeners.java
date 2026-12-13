package app.kaaj.matching.internal;

import app.kaaj.credential.CredentialExpired;
import app.kaaj.credential.CredentialRemoved;
import app.kaaj.credential.CredentialVerified;
import app.kaaj.job.JobPublished;
import app.kaaj.seeker.ProfileUpdated;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/**
 * Model: embeds again what just changed, after the change's commit and on another thread, without a transaction of its
 * own (Gemini may take seconds). A profile saved, a document verified, expired or removed (the documents are in the
 * profile's text), a post gone live. Edits of a live post publish no event: the sweep notices them
 * ({@link EmbeddingSweep}), and also catches anything these listeners missed.
 */
@Component
class EmbeddingListeners {
    private final Embeddings embeddings;

    EmbeddingListeners(Embeddings embeddings) {
        this.embeddings = embeddings;
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void on(ProfileUpdated event) {
        embeddings.refreshProfile(event.ownerId());
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void on(CredentialVerified event) {
        embeddings.refreshProfile(event.userId());
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void on(CredentialExpired event) {
        embeddings.refreshProfile(event.userId());
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void on(CredentialRemoved event) {
        embeddings.refreshProfile(event.userId());
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void on(JobPublished event) {
        embeddings.refreshJob(event.jobId());
    }
}
