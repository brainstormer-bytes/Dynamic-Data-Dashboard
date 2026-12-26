package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.dto.LoginRequest;
import com.axlero.dashboard.Criteria_API.authentication.dto.LoginResponse;
import com.axlero.dashboard.Criteria_API.authentication.dto.UserResponse;
import com.axlero.dashboard.Criteria_API.security.enums.Role;
import com.axlero.dashboard.Criteria_API.authentication.entity.RefreshToken;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import com.axlero.dashboard.Criteria_API.authentication.security.JwtService;
import com.axlero.dashboard.Criteria_API.ratelimit.service.RateLimiter;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final UserRepository userRepository;

    private final RateLimiter rateLimiter;
    private static final int MAX_LOGIN_FAILURES = 5;
    private static final Duration LOGIN_FAILURE_PERIOD = Duration.ofMinutes(10);

    /**
     * AuthenticationManager -> DaoAuthenticationProvider -> CustomUserDetailsService.loadUserByUsername()
     * -> PasswordEncoder.matches() -> account status checks -> authenticated token. Then JWTs are issued.
     * Bad credentials / locked / disabled accounts throw and are mapped in GlobalExceptionHandler.
     *
     * Lockout (openapi 2.5.0): every wrong password on an ACTIVE account adds 1 to users.failed_login_attempts and the
     * 5th sets status LOCKED; a success sets the counter back to 0. noRollbackFor matters here: the failure is
     * counted by an UPDATE and the exception is thrown afterwards, so without it the count would be rolled back.
     * A correct password on a LOCKED account is not a failure; it gets 403 from the post-authentication check.
     */
    @Transactional
    public LoginResponse login(LoginRequest request) {
        String failureKey = "login-failures:" + request.email();
        RateLimiter.Decision decision = rateLimiter.peek(failureKey, MAX_LOGIN_FAILURES, LOGIN_FAILURE_PERIOD);
        if (!decision.allowed()) {
            throw ApiException.tooManyRequests("Too many failed login attempts. Try again later",
                    decision.retryAfterSeconds());
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (BadCredentialsException e) {
            rateLimiter.tryConsume(failureKey, MAX_LOGIN_FAILURES, LOGIN_FAILURE_PERIOD);
            userRepository.recordFailedLogin(request.email(), MAX_LOGIN_FAILURES); // unknown e-mail: matches no row
            throw e;
        }
        rateLimiter.reset(failureKey);

        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        userRepository.resetFailedLoginAttempts(principal.getId());
        return issueTokens(principal);
    }

    /**
     * Rotation: the used refresh token is revoked and a new pair is issued.
     * If an already-revoked token shows up again it may have been stolen, so every token of that
     * user is revoked. noRollbackFor keeps that revocation when we then throw the 401.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public LoginResponse refresh(String refreshToken) {
        validateRefreshJwt(refreshToken);

        RefreshToken stored = refreshTokenService.findByToken(refreshToken)
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));
        Long userId = stored.getUser().getId();

        if (stored.isRevoked()) {
            refreshTokenService.revokeAllForUser(stored.getUser().getId());
            throw ApiException.unauthorized("Refresh token reuse detected. Please log in again");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Refresh token expired");
        }

        CustomUserDetails principal = new CustomUserDetails(stored.getUser());
        if (!principal.isEnabled() || !principal.isAccountNonLocked()) {
            throw ApiException.forbidden("Account is locked or inactive");
        }

        // The read above is only a pre-check. The real decision is this single atomic UPDATE.
        if (!refreshTokenService.revokeIfActive(stored.getId())) {
            refreshTokenService.revokeAllForUser(userId);
            throw ApiException.unauthorized("Refresh token reuse detected. Please log in again");
        }
        return issueTokens(principal);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.findByToken(refreshToken)
                .ifPresent(t -> refreshTokenService.revokeIfActive(t.getId()));
    }

    private void validateRefreshJwt(String token) {
        Claims claims;
        try {
            claims = jwtService.parseClaims(token);
        } catch (ExpiredJwtException e) {
            throw ApiException.unauthorized("Refresh token expired");
        } catch (JwtException | IllegalArgumentException e) {
            throw ApiException.unauthorized("Invalid refresh token");
        }
        if (!jwtService.isType(claims, JwtService.TYPE_REFRESH)) {
            throw ApiException.unauthorized("Invalid refresh token");
        }
    }

    private LoginResponse issueTokens(CustomUserDetails principal) {
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = jwtService.generateRefreshToken(principal);

        User user = userRepository.getReferenceById(principal.getId());
        Instant refreshExpiry = Instant.now().plus(Duration.ofMillis(jwtService.getRefreshExpirationMs()));
        refreshTokenService.store(user, refreshToken, refreshExpiry);

        UserResponse userResponse = new UserResponse(principal.getId(), principal.getEmail(),
                principal.getDisplayName(), Role.USER);
        return new LoginResponse(accessToken, refreshToken, "Bearer",
                jwtService.getAccessExpirationMs() / 1000, userResponse);
    }
}

