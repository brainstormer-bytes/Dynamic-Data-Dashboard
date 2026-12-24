package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Cleans up expired refresh tokens and revoked tokens older than 7 days.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenCleanupJob {

    private static final Duration REVOKED_RETENTION = Duration.ofDays(7);

    private final RefreshTokenRepository refreshTokenRepository;

    @Scheduled(cron = "${app.auth.refresh-cleanup-cron:0 15 * * * *}")
    @Transactional
    public void cleanup() {
        Instant now = Instant.now();
        int removed = refreshTokenRepository.deleteExpiredOrOldRevoked(now, now.minus(REVOKED_RETENTION));
        if (removed > 0) {
            log.info("Cleaned up {} expired/old revoked refresh tokens", removed);
        }
    }
}
