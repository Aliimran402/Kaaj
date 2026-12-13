package app.kaaj.application.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationSummary;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Model (data access) for {@code job_application} and its timeline. */
interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {

    Optional<JobApplication> findBySeekerIdAndJobId(UUID seekerId, UUID jobId);

    /**
     * Reads and locks the row (SELECT … FOR UPDATE) until the transaction ends: a withdrawal and the employer's decision
     * sent at the same moment run one after the other, and the second sees the first.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from JobApplication a where a.id = :id")
    Optional<JobApplication> lockById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from JobApplication a where a.seekerId = :seekerId and a.jobId = :jobId")
    Optional<JobApplication> lockBySeekerAndJob(@Param("seekerId") UUID seekerId, @Param("jobId") UUID jobId);

    /** Applications (new ones and applying again) in the last 24 hours, for the daily limit. */
    long countBySeekerIdAndAppliedAtAfter(UUID seekerId, Instant since);

    /** "My applications", first page: the latest application first. */
    @Query("""
            select a from JobApplication a
            where a.seekerId = :seekerId and a.status in :statuses
            order by a.appliedAt desc, a.id desc
            """)
    List<JobApplication> seekerFirstPage(@Param("seekerId") UUID seekerId,
                                         @Param("statuses") Collection<ApplicationStatus> statuses, Pageable page);

    /** "My applications" after a cursor (keyset on applied_at, id: nothing skipped or repeated). */
    @Query("""
            select a from JobApplication a
            where a.seekerId = :seekerId and a.status in :statuses
              and (a.appliedAt < :at or (a.appliedAt = :at and a.id < :id))
            order by a.appliedAt desc, a.id desc
            """)
    List<JobApplication> seekerAfter(@Param("seekerId") UUID seekerId,
                                     @Param("statuses") Collection<ApplicationStatus> statuses,
                                     @Param("at") Instant at, @Param("id") UUID id, Pageable page);

    /** A post's applicants, first page: the earliest application first, so everyone is looked at in turn. */
    @Query("""
            select a from JobApplication a
            where a.jobId = :jobId and a.status in :statuses
            order by a.appliedAt asc, a.id asc
            """)
    List<JobApplication> jobFirstPage(@Param("jobId") UUID jobId,
                                      @Param("statuses") Collection<ApplicationStatus> statuses, Pageable page);

    @Query("""
            select a from JobApplication a
            where a.jobId = :jobId and a.status in :statuses
              and (a.appliedAt > :at or (a.appliedAt = :at and a.id > :id))
            order by a.appliedAt asc, a.id asc
            """)
    List<JobApplication> jobAfter(@Param("jobId") UUID jobId, @Param("statuses") Collection<ApplicationStatus> statuses,
                                  @Param("at") Instant at, @Param("id") UUID id, Pageable page);

    /** How many of the job seeker's applications are in each status. */
    @Query("select a.status as status, count(a) as total from JobApplication a where a.seekerId = :seekerId group by a.status")
    List<StatusCount> countsForSeeker(@Param("seekerId") UUID seekerId);

    /** How many of a post's applications are in each status. */
    @Query("select a.status as status, count(a) as total from JobApplication a where a.jobId = :jobId group by a.status")
    List<StatusCount> countsForJob(@Param("jobId") UUID jobId);

    /** How many of each post's applications are in each status ("My jobs", M3-2). */
    @Query("""
            select a.jobId as jobId, a.status as status, count(a) as total from JobApplication a
            where a.jobId in :jobIds group by a.jobId, a.status
            """)
    List<JobStatusCount> countsForJobs(@Param("jobIds") Collection<UUID> jobIds);

    /** Every application to a post, without the timeline ({@link app.kaaj.application.Hiring}, M3-2). */
    @Query("""
            select new app.kaaj.application.ApplicationSummary(a.id, a.jobId, a.seekerId, a.status, a.appliedAt, a.updatedAt)
            from JobApplication a where a.jobId = :jobId
            """)
    List<ApplicationSummary> summariesForJob(@Param("jobId") UUID jobId);

    @Query("""
            select new app.kaaj.application.ApplicationSummary(a.id, a.jobId, a.seekerId, a.status, a.appliedAt, a.updatedAt)
            from JobApplication a where a.id = :id
            """)
    Optional<ApplicationSummary> summaryById(@Param("id") UUID id);

    /** The posts a job seeker has applied to, withdrawn ones included (M3-1 leaves them out of "Jobs for you"). */
    @Query("select a.jobId from JobApplication a where a.seekerId = :seekerId")
    List<UUID> jobIdsOfSeeker(@Param("seekerId") UUID seekerId);

    /** One line of a count by status. */
    interface StatusCount {
        ApplicationStatus getStatus();
        long getTotal();
    }

    /** One line of a count by post and status. */
    interface JobStatusCount {
        UUID getJobId();
        ApplicationStatus getStatus();
        long getTotal();
    }
}
