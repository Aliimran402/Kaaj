package app.kaaj.identity.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.identity.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByEmail(String email);
    Optional<AppUser> findByGoogleSub(String googleSub);
    boolean existsByRole(Role role);
    long countByRole(Role role);

    /** Reads and locks the row (SELECT … FOR UPDATE) until the transaction ends: two admins deleting at once wait in turn. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id")
    Optional<AppUser> lockById(@Param("id") UUID id);

    /** The admin's list of accounts, first page: newest first. {@code pattern} is a lower-case LIKE pattern. */
    @Query("""
            select u from AppUser u
            where u.role in :roles and lower(u.email) like :pattern
            order by u.createdAt desc, u.id desc
            """)
    List<AppUser> listFirstPage(@Param("roles") Collection<Role> roles, @Param("pattern") String pattern, Pageable page);

    /** The admin's list after a cursor (keyset pagination on created_at, id: no rows skipped or repeated). */
    @Query("""
            select u from AppUser u
            where u.role in :roles and lower(u.email) like :pattern
              and (u.createdAt < :at or (u.createdAt = :at and u.id < :id))
            order by u.createdAt desc, u.id desc
            """)
    List<AppUser> listAfter(@Param("roles") Collection<Role> roles, @Param("pattern") String pattern,
                            @Param("at") Instant at, @Param("id") UUID id, Pageable page);
}
