package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.repository.PasswordResetTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Removes expired password-reset tokens (older than the 15-minute validity window).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PasswordResetTokenCleanupJob {

    private static final Duration TOKEN_LIFETIME = Duration.ofMinutes(15);

    private final PasswordResetTokenRepository passwordResetTokenRepository;

    @Scheduled(cron = "${app.auth.reset-cleanup-cron:0 30 * * * *}")
    @Transactional
    public void cleanup() {
        int removed = passwordResetTokenRepository.deleteExpired(Instant.now().minus(TOKEN_LIFETIME));
        if (removed > 0) {
            log.info("Cleaned up {} expired password-reset tokens", removed);
        }
    }
}
