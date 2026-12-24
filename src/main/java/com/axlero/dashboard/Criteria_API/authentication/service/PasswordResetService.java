package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.entity.PasswordResetToken;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.authentication.repository.PasswordResetTokenRepository;
import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.ratelimit.service.RateLimiter;
import com.axlero.dashboard.Criteria_API.authentication.security.ResetTokens;
import com.axlero.dashboard.Criteria_API.authentication.event.PasswordResetRequestedEvent;
import com.axlero.dashboard.Criteria_API.authentication.validation.PasswordPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * POST /auth/unlock and POST /auth/reset-password.
 *
 * Unlock never reveals whether an e-mail is registered: it returns normally in every case (the controller answers
 * 202), including when the per-e-mail limit is hit, and the per-e-mail counter is consumed for known and unknown
 * addresses alike. The mail itself is sent asynchronously after commit, so a slow SMTP server does not make the
 * known-address path measurably slower.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    /** A reset link works for 15 minutes from the moment its row was created, and exactly once. */
    public static final Duration TOKEN_VALIDITY = Duration.ofMinutes(15);

    /** Per-address cap on reset mails: 3 per 15 minutes (burst 3, then one every 5 minutes). */
    private static final int UNLOCK_EMAIL_CAPACITY = 3;
    private static final Duration UNLOCK_EMAIL_PERIOD = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void requestReset(String email) {
        RateLimiter.Decision decision = rateLimiter.tryConsume(
                "unlock-email:" + email, UNLOCK_EMAIL_CAPACITY, UNLOCK_EMAIL_PERIOD);
        if (!decision.allowed()) {
            log.warn("Password reset mail suppressed: per-address limit reached");
            return; // still 202: a different answer here would tell an attacker the address is worth mailing
        }
        userRepository.findByEmail(email).ifPresent(this::issueToken);
    }

    private void issueToken(User user) {
        Long userId = user.getId();
        String email = user.getEmail();
        String displayName = user.getDisplayName();
        String rawToken = ResetTokens.generate();

        tokenRepository.deleteAllByUserId(userId); // only the newest link works, one live row per user
        PasswordResetToken row = new PasswordResetToken();
        row.setUser(userRepository.getReferenceById(userId)); // the delete above clears the persistence context
        row.setTokenHash(ResetTokens.sha256Hex(rawToken)); // only the SHA-256 hash is ever stored
        tokenRepository.saveAndFlush(row);

        eventPublisher.publishEvent(new PasswordResetRequestedEvent(email, displayName, rawToken));
    }

    /**
     * Consumes the single-use token, sets the new password, resets the failed-login counter (LOCKED becomes ACTIVE,
     * SUSPENDED / INACTIVE stay) and revokes every refresh token of the user.
     * Everything is one transaction: if any step fails the token is not consumed.
     */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        // Policy first: a typo in the new password must not burn the link.
        PasswordPolicy.check(newPassword).ifPresent(message -> {
            throw ApiException.invalidField("newPassword", message);
        });

        String tokenHash = ResetTokens.sha256Hex(rawToken);
        Long userId = tokenRepository.findUserIdByTokenHash(tokenHash).orElseThrow(PasswordResetService::invalidToken);

        // The decision is this one atomic DELETE (single use + 15 minutes), not the read above.
        if (tokenRepository.deleteIfValid(tokenHash, Instant.now().minus(TOKEN_VALIDITY)) != 1) {
            throw invalidToken();
        }

        userRepository.applyPasswordReset(userId, passwordEncoder.encode(newPassword));
        tokenRepository.deleteAllByUserId(userId);
        refreshTokenService.revokeAllForUser(userId);

        // The in-memory failed-login throttle would otherwise keep answering 429 for up to 10 more minutes.
        userRepository.findById(userId).ifPresent(user -> rateLimiter.reset("login-failures:" + user.getEmail()));
    }

    /** Same answer for unknown, used and expired tokens. */
    private static ApiException invalidToken() {
        return ApiException.badRequest("Invalid or expired token");
    }
}
