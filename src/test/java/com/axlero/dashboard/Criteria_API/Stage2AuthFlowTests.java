package com.axlero.dashboard.Criteria_API;

import com.axlero.dashboard.Criteria_API.dto.LoginRequest;
import com.axlero.dashboard.Criteria_API.dto.LoginResponse;
import com.axlero.dashboard.Criteria_API.dto.RegisterRequest;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.security.ResetTokens;
import com.axlero.dashboard.Criteria_API.service.AuthService;
import com.axlero.dashboard.Criteria_API.service.PasswordResetRequestedEvent;
import com.axlero.dashboard.Criteria_API.service.PasswordResetService;
import com.axlero.dashboard.Criteria_API.service.RegisterService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stage 2 flow against the real test Postgres (TEST_DB_*). Deliberately NOT @Transactional: lockout counting must
 * survive the exception that login throws, and that only proves itself when every service call really commits.
 * Each test registers its own users (random e-mail) and removes them afterwards (refresh and reset tokens cascade).
 * The rate limiter and the mail sender are switched off by the test profile; the raw reset token is taken from the
 * published event instead of an inbox.
 */
@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
class Stage2AuthFlowTests {

    private static final String PASSWORD = "Secret123!";
    private static final String NEW_PASSWORD = "Brand-New456?";

    @Autowired
    RegisterService registerService;
    @Autowired
    AuthService authService;
    @Autowired
    PasswordResetService passwordResetService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ApplicationEvents events;

    private final List<String> emails = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (String email : emails) {
            jdbc.update("delete from users where email = ?", email);
        }
        emails.clear();
    }

    // ------------------------------------------------------------ helpers

    private String registerUser() {
        String email = "stage2." + UUID.randomUUID() + "@test.local";
        emails.add(email);
        registerService.register(new RegisterRequest(email, PASSWORD, "Stage Two"));
        return email;
    }

    private void wrongPassword(String email) {
        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest(email, "Wrong-Pass1!")));
    }

    private void lock(String email) {
        for (int i = 0; i < 5; i++) {
            wrongPassword(email);
        }
        assertEquals("LOCKED", status(email));
    }

    private String status(String email) {
        return jdbc.queryForObject("select status from users where email = ?", String.class, email);
    }

    private int attempts(String email) {
        Integer value = jdbc.queryForObject(
                "select failed_login_attempts from users where email = ?", Integer.class, email);
        return value == null ? -1 : value;
    }

    private String requestToken(String email) {
        passwordResetService.requestReset(email);
        return events.stream(PasswordResetRequestedEvent.class)
                .filter(e -> e.email().equals(email))
                .reduce((first, second) -> second)   // the newest request
                .orElseThrow()
                .rawToken();
    }

    private long tokenRows(String email) {
        Long count = jdbc.queryForObject(
                "select count(*) from password_reset_tokens t join users u on u.id = t.user_id where u.email = ?",
                Long.class, email);
        return count == null ? -1 : count;
    }

    // ------------------------------------------------------------ password policy

    @Test
    void registrationEnforcesThePasswordPolicy() {
        String email = "stage2." + UUID.randomUUID() + "@test.local";
        emails.add(email);

        ApiException ex = assertThrows(ApiException.class,
                () -> registerService.register(new RegisterRequest(email, "alllowercase1", "Weak")));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("password", ex.getFieldErrors().get(0).field());
    }

    // ------------------------------------------------------------ lockout

    @Test
    void fifthWrongPasswordLocksTheAccountAndTheCountSurvivesTheException() {
        String email = registerUser();

        for (int i = 1; i <= 4; i++) {
            wrongPassword(email);
            assertEquals(i, attempts(email));
            assertEquals("ACTIVE", status(email));
        }
        wrongPassword(email);
        assertEquals("LOCKED", status(email));
        assertEquals(5, attempts(email));

        // right password on a LOCKED account: 403 path, and it is not counted as a failure
        assertThrows(LockedException.class, () -> authService.login(new LoginRequest(email, PASSWORD)));
        // wrong password on a LOCKED account: still the generic 401 path, state unchanged
        wrongPassword(email);
        assertEquals(5, attempts(email));
        assertEquals("LOCKED", status(email));
    }

    @Test
    void successfulLoginResetsTheCounter() {
        String email = registerUser();
        wrongPassword(email);
        wrongPassword(email);
        wrongPassword(email);
        assertEquals(3, attempts(email));

        LoginResponse response = authService.login(new LoginRequest(email, PASSWORD));

        assertNotNull(response.accessToken());
        assertEquals(0, attempts(email));
    }

    @Test
    void wrongPasswordsForAnUnknownEmailChangeNothingAndThrowTheSameError() {
        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("stage2.nobody." + UUID.randomUUID() + "@test.local", PASSWORD)));
    }

    // ------------------------------------------------------------ unlock (no enumeration, hash only)

    @Test
    void unlockReturnsNormallyForUnknownAndKnownEmailButOnlyKnownGetsAToken() {
        String known = registerUser();
        String unknown = "stage2.unknown." + UUID.randomUUID() + "@test.local";

        passwordResetService.requestReset(unknown);   // no exception, nothing observable
        passwordResetService.requestReset(known);

        List<String> mailedTo = events.stream(PasswordResetRequestedEvent.class)
                .map(PasswordResetRequestedEvent::email).toList();
        assertEquals(List.of(known), mailedTo);
    }

    @Test
    void onlyTheSha256HashIsStoredAndANewRequestReplacesTheOldLink() {
        String email = registerUser();

        String first = requestToken(email);
        String stored = jdbc.queryForObject(
                "select t.token_hash from password_reset_tokens t join users u on u.id = t.user_id where u.email = ?",
                String.class, email);
        assertEquals(ResetTokens.sha256Hex(first), stored);
        assertNotEquals(first, stored);

        String second = requestToken(email);
        assertNotEquals(first, second);
        assertEquals(1, tokenRows(email), "one live link per user");

        ApiException ex = assertThrows(ApiException.class, () -> passwordResetService.resetPassword(first, NEW_PASSWORD));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());   // the replaced link is dead
        passwordResetService.resetPassword(second, NEW_PASSWORD); // the newest still works
    }

    // ------------------------------------------------------------ reset

    @Test
    void resetUnlocksTheAccountSetsTheNewPasswordAndIsSingleUse() {
        String email = registerUser();
        lock(email);
        String token = requestToken(email);

        passwordResetService.resetPassword(token, NEW_PASSWORD);

        assertEquals("ACTIVE", status(email));
        assertEquals(0, attempts(email));
        assertEquals(0, tokenRows(email));
        assertNotNull(authService.login(new LoginRequest(email, NEW_PASSWORD)).accessToken());
        wrongPasswordWith(email, PASSWORD);   // the old password is gone

        ApiException reuse = assertThrows(ApiException.class, () -> passwordResetService.resetPassword(token, "Another-One789#"));
        assertEquals(HttpStatus.BAD_REQUEST, reuse.getStatus());
    }

    private void wrongPasswordWith(String email, String password) {
        assertThrows(BadCredentialsException.class, () -> authService.login(new LoginRequest(email, password)));
    }

    @Test
    void anExpiredTokenIsRejectedAndChangesNothing() {
        String email = registerUser();
        String token = requestToken(email);
        jdbc.update("update password_reset_tokens set created_at = now() - interval '20 minutes' "
                + "where user_id = (select id from users where email = ?)", email);

        ApiException ex = assertThrows(ApiException.class, () -> passwordResetService.resetPassword(token, NEW_PASSWORD));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertNotNull(authService.login(new LoginRequest(email, PASSWORD)).accessToken()); // old password still valid
    }

    @Test
    void aWeakNewPasswordIsRejectedWithoutBurningTheToken() {
        String email = registerUser();
        String token = requestToken(email);

        ApiException ex = assertThrows(ApiException.class, () -> passwordResetService.resetPassword(token, "weak"));
        assertEquals("newPassword", ex.getFieldErrors().get(0).field());
        assertEquals(1, tokenRows(email));

        passwordResetService.resetPassword(token, NEW_PASSWORD);   // same token still works
        assertEquals(0, tokenRows(email));
    }

    @Test
    void anUnknownTokenGetsTheSameAnswerAsAnExpiredOne() {
        ApiException ex = assertThrows(ApiException.class,
                () -> passwordResetService.resetPassword(ResetTokens.generate(), NEW_PASSWORD));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("Invalid or expired token", ex.getMessage());
    }

    @Test
    void resetRevokesEveryRefreshToken() {
        String email = registerUser();
        String refreshToken = authService.login(new LoginRequest(email, PASSWORD)).refreshToken();

        passwordResetService.resetPassword(requestToken(email), NEW_PASSWORD);

        assertThrows(ApiException.class, () -> authService.refresh(refreshToken));
    }

    @Test
    void resetKeepsASuspendedAccountSuspended() {
        String email = registerUser();
        jdbc.update("update users set status = 'SUSPENDED' where email = ?", email);

        passwordResetService.resetPassword(requestToken(email), NEW_PASSWORD);

        assertEquals("SUSPENDED", status(email));
        // correct new password, but an admin-suspended account still cannot log in
        assertThrows(LockedException.class, () -> authService.login(new LoginRequest(email, NEW_PASSWORD)));
    }

    @Test
    void theTokenStoredInTheDatabaseHasTheShapeTheCheckConstraintRequires() {
        String email = registerUser();
        requestToken(email);
        String stored = jdbc.queryForObject(
                "select t.token_hash from password_reset_tokens t join users u on u.id = t.user_id where u.email = ?",
                String.class, email);
        assertTrue(stored.matches("^[0-9a-f]{64}$"));
    }
}
