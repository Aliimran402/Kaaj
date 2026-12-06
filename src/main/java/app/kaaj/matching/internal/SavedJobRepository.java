package app.kaaj.matching.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Model: the {@code saved_job} rows. */
interface SavedJobRepository extends JpaRepository<SavedJob, SavedJob.Key> {

    long countByIdUserId(UUID userId);

    /** The ids of every post the person saved, the most recently saved first. */
    @Query("select s.id.jobId from SavedJob s where s.id.userId = :userId order by s.savedAt desc, s.id.jobId desc")
    List<UUID> findJobIds(@Param("userId") UUID userId);
}
