package app.kaaj.job.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.job.JobStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Model (data access) for the {@code job} table. */
interface JobRepository extends JpaRepository<Job, UUID> {

    Optional<Job> findByIdAndEmployerId(UUID id, UUID employerId);

    /** Every post of one employer, whatever its status. */
    @Query("select j.id from Job j where j.employerId = :employerId")
    List<UUID> findIdsByEmployerId(@Param("employerId") UUID employerId);

    Optional<Job> findByIdempotencyKey(UUID idempotencyKey);

    boolean existsByTitleEnOrTitleBn(String titleEn, String titleBn);

    /** Concurrent generators check for duplicate titles one batch at a time, until the transaction ends. */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('kaaj.demo.jobs'))", nativeQuery = true)
    int lockDemoBatch();

    /**
     * One of the employer's posts, read and locked (SELECT … FOR UPDATE) until the transaction ends, so an employer's
     * action and the hourly closing never change the same post at once: the second one sees the new status.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.id = :id and j.employerId = :employerId")
    Optional<Job> lockOwn(@Param("id") UUID id, @Param("employerId") UUID employerId);

    /** Any post, read and locked, for scam screening and moderation (M3-6). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.id = :id")
    Optional<Job> lockById(@Param("id") UUID id);

    /** Posts whose automatic screening started before {@code before} and never finished, oldest first. */
    @Query("""
            select j.id from Job j
            where j.status = :status and j.statusReason = :reason and j.updatedAt < :before
            order by j.updatedAt
            """)
    List<UUID> findWaiting(@Param("status") JobStatus status, @Param("reason") String reason,
                           @Param("before") Instant before, Pageable page);

    /** Drafts waiting for the employer's verification, locked. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.employerId = :employerId and j.status = :status and j.statusReason = :reason")
    List<Job> lockWaiting(@Param("employerId") UUID employerId, @Param("status") JobStatus status,
                          @Param("reason") String reason);

    /** One employer's posts in these statuses, locked (an employer's suspension and reactivation). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.employerId = :employerId and j.status in :statuses")
    List<Job> lockByEmployer(@Param("employerId") UUID employerId, @Param("statuses") Collection<JobStatus> statuses);

    /** Live or paused posts whose 30 days are over, locked. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.status in :statuses and j.expiresAt <= :now")
    List<Job> lockExpired(@Param("statuses") Collection<JobStatus> statuses, @Param("now") Instant now);

    /** "My jobs", first page: newest first. {@code pattern} is a lower-case LIKE pattern such as {@code %driver%}. */
    @Query("""
            select j from Job j
            where j.employerId = :employerId and j.status in :statuses
              and (lower(j.titleBn) like :pattern or lower(j.titleEn) like :pattern)
            order by j.createdAt desc, j.id desc
            """)
    List<Job> listFirstPage(@Param("employerId") UUID employerId, @Param("statuses") Collection<JobStatus> statuses,
                            @Param("pattern") String pattern, Pageable page);

    /** "My jobs" after a cursor (keyset pagination on created_at, id: no rows skipped or repeated). */
    @Query("""
            select j from Job j
            where j.employerId = :employerId and j.status in :statuses
              and (lower(j.titleBn) like :pattern or lower(j.titleEn) like :pattern)
              and (j.createdAt < :at or (j.createdAt = :at and j.id < :id))
            order by j.createdAt desc, j.id desc
            """)
    List<Job> listAfter(@Param("employerId") UUID employerId, @Param("statuses") Collection<JobStatus> statuses,
                        @Param("pattern") String pattern, @Param("at") Instant at, @Param("id") UUID id,
                        Pageable page);

    /** Number of posts per status, for the tabs on "My jobs". */
    @Query("select j.status, count(j) from Job j where j.employerId = :employerId group by j.status")
    List<Object[]> countByStatus(@Param("employerId") UUID employerId);

    /**
     * Every post of one employer, in one statement (reposts point at the employer's own earlier posts, and Postgres
     * checks that at the end of the statement). Applications and saved jobs on them go too: ON DELETE CASCADE.
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from Job j where j.employerId = :employerId")
    int deleteAllByEmployerId(@Param("employerId") UUID employerId);
}
