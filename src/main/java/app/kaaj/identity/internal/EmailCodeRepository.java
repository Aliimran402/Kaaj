package app.kaaj.identity.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EmailCodeRepository extends JpaRepository<EmailCode, UUID> {
    Optional<EmailCode> findFirstByEmailAndPurposeOrderByCreatedAtDesc(String email, String purpose);
    long countByEmailAndCreatedAtAfter(String email, Instant after);

    /** Every code sent to this address, when its account is deleted. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from EmailCode c where c.email = :email")
    int deleteByEmail(@Param("email") String email);
}
