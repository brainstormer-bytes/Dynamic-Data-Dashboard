package com.axlero.dashboard.Criteria_API.authentication.repository;

import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Row lock used by POST /workspaces so two parallel creates cannot both pass the 5-workspace limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    /**
     * One atomic UPDATE per failed login: counts the failure and sets LOCKED on the failure that reaches
     * {@code max}. Only ACTIVE accounts are counted, so a LOCKED / SUSPENDED / INACTIVE account never changes
     * state because of someone guessing its password, and an unknown e-mail matches nothing.
     * Two parallel wrong guesses cannot both read the same counter (no read-modify-write in Java).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE users
               SET failed_login_attempts = failed_login_attempts + 1,
                   status = CASE WHEN failed_login_attempts + 1 >= :max THEN 'LOCKED' ELSE status END
             WHERE email = :email AND status = 'ACTIVE'
            """, nativeQuery = true)
    int recordFailedLogin(@Param("email") String email, @Param("max") int max);

    /** After a successful login: consecutive failures start again at 0 (no write when it is already 0). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE users SET failed_login_attempts = 0 WHERE id = :id AND failed_login_attempts > 0", nativeQuery = true)
    int resetFailedLoginAttempts(@Param("id") Long id);

    /**
     * Password reset: new BCrypt hash, counter back to 0, LOCKED becomes ACTIVE. SUSPENDED and INACTIVE keep their
     * status (openapi 2.5.0), so a reset can never re-enable an account an admin disabled.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE users
               SET password = :passwordHash,
                   failed_login_attempts = 0,
                   status = CASE WHEN status = 'LOCKED' THEN 'ACTIVE' ELSE status END
             WHERE id = :id
            """, nativeQuery = true)
    int applyPasswordReset(@Param("id") Long id, @Param("passwordHash") String passwordHash);
}
