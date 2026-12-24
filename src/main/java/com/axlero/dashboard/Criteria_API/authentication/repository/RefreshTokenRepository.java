package com.axlero.dashboard.Criteria_API.authentication.repository;

import com.axlero.dashboard.Criteria_API.authentication.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update RefreshToken r set r.revoked = true where r.user.id = :userId and r.revoked = false")
    int revokeAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("update RefreshToken r set r.revoked = true where r.id = :id and r.revoked = false")
    int revokeIfActive(@Param("id") Long id);

    @Modifying
    @Query("delete from RefreshToken r where r.expiresAt <= :now or (r.revoked = true and r.createdAt <= :cutoff)")
    int deleteExpiredOrOldRevoked(@Param("now") Instant now, @Param("cutoff") Instant cutoff);
}