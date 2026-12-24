package com.axlero.dashboard.Criteria_API.authentication.repository;

import com.axlero.dashboard.Criteria_API.authentication.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Query("select t.user.id from PasswordResetToken t where t.tokenHash = :hash")
    Optional<Long> findUserIdByTokenHash(@Param("hash") String hash);

    /**
     * Consumes the token: ONE atomic DELETE that only matches a row younger than the cutoff (now - 15 minutes).
     * 1 = this caller used the token, 0 = it was already used, expired or never existed. Two requests with the same
     * token race on this statement and exactly one gets 1, which is what makes the link single-use.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.tokenHash = :hash and t.createdAt > :cutoff")
    int deleteIfValid(@Param("hash") String hash, @Param("cutoff") Instant cutoff);

    /** Invalidates every outstanding link of a user (a new request replaces the old link; a reset removes the rest). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.createdAt <= :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
