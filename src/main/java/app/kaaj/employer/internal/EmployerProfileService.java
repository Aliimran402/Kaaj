package app.kaaj.employer.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.identity.AuditLog;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.FileStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Model: the employer's own business profile and document, and the public {@link EmployerDirectory}. */
@Service
@Transactional
class EmployerProfileService implements EmployerDirectory {
    private final EmployerRepository employers;
    private final FileStore files;
    private final AuditLog auditLog;

    EmployerProfileService(EmployerRepository employers, FileStore files, AuditLog auditLog) {
        this.employers = employers;
        this.files = files;
        this.auditLog = auditLog;
    }

    @Transactional(readOnly = true)
    Optional<Employer> findOwn(UUID ownerId) {
        return employers.findByOwnerId(ownerId);
    }

    /** Creates the profile the first time, and updates it after that. */
    Employer save(UUID ownerId, Employer.Details details) {
        Instant now = Instant.now();
        Optional<Employer> existing = employers.lockByOwnerId(ownerId);
        if (existing.isPresent()) {
            existing.get().updateDetails(details, now);
            return existing.get();
        }
        return employers.save(Employer.create(ownerId, details, now));
    }

    /**
     * The owner's account is being deleted ({@link app.kaaj.identity.AccountDeleted}); the job module has already
     * deleted the posts. The profile goes, the trade licence or NID file after the transaction commits, and so do the
     * admin's audit rows about it (they hold the business name).
     */
    void deleteAllOf(UUID ownerId) {
        employers.lockByOwnerId(ownerId).ifPresent(employer -> {
            employers.delete(employer);
            auditLog.forget(List.of("employer:" + employer.getId()));
            if (employer.getDocumentKey() != null) deleteLegacyAttachmentAfterCommit(employer.getDocumentKey());
        });
    }

    /** Sends the profile for review again, for example after a rejection. */
    Employer submit(UUID ownerId) {
        Employer employer = employers.lockByOwnerId(ownerId)
                .orElseThrow(() -> ApiException.notFound("employer.profile.missing"));
        employer.submit(Instant.now());
        return employer;
    }

    // ---- EmployerDirectory: the public API for other modules

    @Override
    @Transactional(readOnly = true)
    public Optional<EmployerSummary> findById(UUID employerId) {
        return employers.findById(employerId).map(Employer::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EmployerSummary> findByOwner(UUID ownerUserId) {
        return employers.findByOwnerId(ownerUserId).map(Employer::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, EmployerSummary> findAllById(Collection<UUID> employerIds) {
        return employers.findAllById(employerIds).stream()
                .map(Employer::toSummary)
                .collect(Collectors.toMap(EmployerSummary::id, Function.identity()));
    }

    /** Account erasure also removes files attached before profile-only approval. */
    private void deleteLegacyAttachmentAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                files.delete(key);
            }
        });
    }
}
