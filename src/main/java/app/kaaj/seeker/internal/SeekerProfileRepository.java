package app.kaaj.seeker.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Model (data access) for the {@code seeker_profile} table and its work history. */
interface SeekerProfileRepository extends JpaRepository<SeekerProfile, UUID> {

    Optional<SeekerProfile> findByOwnerId(UUID ownerId);

    List<SeekerProfile> findAllByOwnerIdIn(Collection<UUID> ownerIds);

    /**
     * Reads and locks the row (SELECT … FOR UPDATE) until the transaction ends, so a save and a photo upload sent at
     * the same moment (two tabs, a double tap) run one after the other instead of overwriting each other.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SeekerProfile p where p.ownerId = :ownerId")
    Optional<SeekerProfile> lockByOwnerId(@Param("ownerId") UUID ownerId);
}
