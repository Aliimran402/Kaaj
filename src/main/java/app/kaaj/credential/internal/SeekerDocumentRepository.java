package app.kaaj.credential.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.credential.DocumentType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Model (data access) for the {@code seeker_document} table. */
interface SeekerDocumentRepository extends JpaRepository<SeekerDocument, UUID> {

    // Account erasure includes historical rows hidden by the entity's scope restriction.
    interface StoredUpload {
        UUID getId();
        String getFileKey();
    }

    @Query(value = "select id, file_key as \"fileKey\" from seeker_document where user_id = :userId", nativeQuery = true)
    List<StoredUpload> storedUploads(@Param("userId") UUID userId);

    /** One job seeker's documents, newest first. */
    List<SeekerDocument> findByUserIdOrderByCreatedAtDesc(UUID userId);

    boolean existsByUserId(UUID userId);

    Optional<SeekerDocument> findByIdAndUserId(UUID id, UUID userId);

    /** The document whose current photo came with this Idempotency-Key (M1-1: uploads safe to retry). */
    Optional<SeekerDocument> findByUploadKey(UUID uploadKey);

    List<SeekerDocument> findByUserIdInAndStatus(Collection<UUID> userIds, DocumentStatus status);

    long countByStatus(DocumentStatus status);

    /** The same document number, verified on someone else's account. */
    boolean existsByStatusAndTypeAndDocNumberAndUserIdNot(DocumentStatus status, DocumentType type, String docNumber,
                                                         UUID userId);

    /**
     * Reads and locks the row (SELECT … FOR UPDATE) until the transaction ends: the background check, a retake, a
     * removal and an admin's decision on the same document then run one after the other.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from SeekerDocument d where d.id = :id")
    Optional<SeekerDocument> lockById(@Param("id") UUID id);

    /** A queue tab, first page: oldest upload first. */
    @Query("""
            select d from SeekerDocument d
            where d.status = :status
            order by d.createdAt asc, d.id asc
            """)
    List<SeekerDocument> queueFirstPage(@Param("status") DocumentStatus status, Pageable page);

    /** A queue tab after a cursor (keyset pagination on created_at, id: no rows skipped or repeated). */
    @Query("""
            select d from SeekerDocument d
            where d.status = :status
              and (d.createdAt > :at or (d.createdAt = :at and d.id > :id))
            order by d.createdAt asc, d.id asc
            """)
    List<SeekerDocument> queueAfter(@Param("status") DocumentStatus status, @Param("at") Instant at,
                                    @Param("id") UUID id, Pageable page);

    /**
     * Uploads whose check never started (nobody picked up the event, for example after a restart) or started so long
     * ago that it must have died.
     */
    @Query("""
            select d.id from SeekerDocument d
            where d.status = app.kaaj.credential.internal.DocumentStatus.PENDING
              and ((d.checkStartedAt is null and d.updatedAt < :quietSince) or d.checkStartedAt < :staleSince)
            order by d.updatedAt asc
            """)
    List<UUID> findUnchecked(@Param("quietSince") Instant quietSince, @Param("staleSince") Instant staleSince,
                             Pageable page);

    /** Verified documents whose last valid day is on or before {@code until}, for the daily job. */
    @Query("""
            select d from SeekerDocument d
            where d.status = app.kaaj.credential.internal.DocumentStatus.VERIFIED
              and d.expiresOn is not null and d.expiresOn <= :until
            order by d.expiresOn asc
            """)
    List<SeekerDocument> findVerifiedExpiringBy(@Param("until") LocalDate until);
}
