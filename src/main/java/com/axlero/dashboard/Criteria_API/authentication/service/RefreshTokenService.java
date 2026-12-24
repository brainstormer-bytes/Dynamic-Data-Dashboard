package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.entity.RefreshToken;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.authentication.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public RefreshToken store(User user, String rawToken, Instant expiresAt) {
        RefreshToken entity = new RefreshToken();
        entity.setUser(user);
        entity.setTokenHash(hash(rawToken));
        entity.setExpiresAt(expiresAt);
        return refreshTokenRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public Optional<RefreshToken> findByToken(String rawToken) {
        return refreshTokenRepository.findByTokenHash(hash(rawToken));
    }

    @Transactional
    public boolean revokeIfActive(Long tokenId) {
        return refreshTokenRepository.revokeIfActive(tokenId) == 1;
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        refreshTokenRepository.revokeAllByUserId(userId);
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
