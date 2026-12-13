package app.kaaj.seeker.internal;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import app.kaaj.seeker.ProfileUpdated;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import app.kaaj.shared.Taxonomy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Model: the job seeker's own profile and photo, and the public {@link SeekerDirectory}. */
@Service
@Transactional
class SeekerProfileService implements SeekerDirectory {
    /** "This month" for work history dates is the month in Bangladesh, not on the server's clock. */
    static final ZoneId BANGLADESH = ZoneId.of("Asia/Dhaka");

    private final SeekerProfileRepository profiles;
    private final FileStore files;
    private final Taxonomy taxonomy;
    private final ApplicationEventPublisher events;

    SeekerProfileService(SeekerProfileRepository profiles, FileStore files, Taxonomy taxonomy,
                         ApplicationEventPublisher events) {
        this.profiles = profiles;
        this.files = files;
        this.taxonomy = taxonomy;
        this.events = events;
    }

    @Transactional(readOnly = true)
    Optional<SeekerProfile> findOwn(UUID ownerId) {
        return profiles.findByOwnerId(ownerId);
    }

    /**
     * Creates the profile the first time, and replaces it with the form's values after that. {@link ProfileUpdated}
     * tells matching (M3-1) to look at the profile again once the change is saved.
     */
    SeekerProfile save(UUID ownerId, SeekerProfile.Details details) {
        List<String> others = details.otherOccupations() == null ? List.of() : details.otherOccupations();
        Stream.concat(Stream.of(details.primaryOccupation()), others.stream())
                .filter(code -> code != null && !code.isBlank())
                .filter(code -> taxonomy.occupation(code.strip()).isEmpty())
                .findFirst()
                .ifPresent(code -> { throw ApiException.badRequest("seeker.occupation.unknown", code); });

        Instant now = Instant.now();
        YearMonth thisMonth = YearMonth.now(BANGLADESH);
        Optional<SeekerProfile> existing = profiles.lockByOwnerId(ownerId);
        SeekerProfile saved;
        if (existing.isPresent()) {
            existing.get().update(details, thisMonth, now);
            saved = existing.get();
        } else {
            saved = profiles.save(SeekerProfile.create(ownerId, details, thisMonth, now));
        }
        events.publishEvent(new ProfileUpdated(ownerId, now));
        return saved;
    }

    /** Stores a new photo (JPEG or PNG, re-encoded so no hidden location data is kept) and deletes the old one. */
    SeekerProfile uploadPhoto(UUID ownerId, byte[] content, String originalName) {
        SeekerProfile profile = profiles.lockByOwnerId(ownerId)
                .orElseThrow(() -> ApiException.conflict("seeker.profile.missing"));
        FileStore.StoredFile stored = files.store(FileKind.PHOTO, content, originalName);
        String replaced = profile.attachPhoto(stored.key(), Instant.now());
        deleteAfterTransaction(stored.key(), replaced);
        return profile;
    }

    SeekerProfile removePhoto(UUID ownerId) {
        SeekerProfile profile = profiles.lockByOwnerId(ownerId)
                .orElseThrow(() -> ApiException.notFound("seeker.profile.missing"));
        String removed = profile.removePhoto(Instant.now());
        deleteAfterTransaction(null, removed);
        return profile;
    }

    /**
     * The job seeker's account is being deleted ({@link app.kaaj.identity.AccountDeleted}): the profile and work
     * history go, and the photo file after the transaction commits.
     */
    void deleteAllOf(UUID ownerId) {
        profiles.lockByOwnerId(ownerId).ifPresent(profile -> {
            String photo = profile.getPhotoKey();
            profiles.delete(profile);
            deleteAfterTransaction(null, photo);
        });
    }

    /** The seeker's own photo. */
    @Transactional(readOnly = true)
    FileStore.FileContent photo(UUID ownerId) {
        return profiles.findByOwnerId(ownerId)
                .map(SeekerProfile::getPhotoKey)
                .flatMap(files::open)
                .orElseThrow(() -> ApiException.notFound("seeker.photo.missing"));
    }

    // ---- SeekerDirectory: the public API for other modules

    @Override
    @Transactional(readOnly = true)
    public Optional<SeekerSummary> findByOwner(UUID ownerUserId) {
        return profiles.findByOwnerId(ownerUserId).map(SeekerProfile::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, SeekerSummary> findAllByOwner(Collection<UUID> ownerUserIds) {
        if (ownerUserIds.isEmpty()) return Map.of();
        return profiles.findAllByOwnerIdIn(ownerUserIds).stream()
                .map(SeekerProfile::toSummary)
                .collect(Collectors.toMap(SeekerSummary::ownerId, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> phoneOf(UUID ownerUserId) {
        return profiles.findByOwnerId(ownerUserId).map(SeekerProfile::getPhone);
    }

    /**
     * After the transaction: saved, so delete the file that is no longer used ({@code unusedKey}); not saved (rolled
     * back), so delete the new file again ({@code newKey}). Either key may be null.
     */
    private void deleteAfterTransaction(String newKey, String unusedKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                String key = status == STATUS_COMMITTED ? unusedKey : newKey;
                if (key != null) files.delete(key);
            }
        });
    }
}
