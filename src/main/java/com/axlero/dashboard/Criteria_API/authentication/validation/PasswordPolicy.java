package com.axlero.dashboard.Criteria_API.authentication.validation;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Password policy (openapi 2.5.0, RegisterRequest.password / ResetPasswordRequest.newPassword): at least 8
 * characters with 1 uppercase, 1 lowercase, 1 digit and 1 special character, at most 72 bytes (BCrypt limit).
 *
 * Same rules as the contract regex ^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9]).{8,}$, written as a single
 * pass so there is no regex backtracking on long input. "Special" means anything that is not A-Z, a-z or 0-9
 * (spaces and non-ASCII letters count). Line breaks are refused, as the regex's "." refuses them too.
 *
 * One place for the rule: the @StrongPassword constraint (request DTOs, field-level 400) and the services
 * (RegisterService, PasswordResetService) both call it, so no code path can skip it.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    /** The first problem as a client-facing message, or empty when the password is acceptable. */
    public static Optional<String> check(String password) {
        if (password == null || password.isEmpty()) {
            return Optional.of("password is required");
        }
        // Every char is at least one byte, so a longer string can never fit; this skips encoding a huge input.
        if (password.length() > MAX_BYTES || password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of("password must be at most " + MAX_BYTES + " bytes");
        }

        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean special = false;
        boolean lineBreak = false;
        int codePoints = 0;
        for (int i = 0; i < password.length(); ) {
            int cp = password.codePointAt(i);
            i += Character.charCount(cp);
            codePoints++;
            if (cp >= 'A' && cp <= 'Z') {
                upper = true;
            } else if (cp >= 'a' && cp <= 'z') {
                lower = true;
            } else if (cp >= '0' && cp <= '9') {
                digit = true;
            } else if (cp == '\n' || cp == '\r' || cp == 0x85 || cp == 0x2028 || cp == 0x2029) {
                lineBreak = true;
            } else {
                special = true;
            }
        }
        if (lineBreak) {
            return Optional.of("password must not contain line breaks");
        }

        List<String> missing = new ArrayList<>();
        if (codePoints < MIN_LENGTH) missing.add(MIN_LENGTH + " or more characters");
        if (!upper) missing.add("an uppercase letter");
        if (!lower) missing.add("a lowercase letter");
        if (!digit) missing.add("a digit");
        if (!special) missing.add("a special character");
        return missing.isEmpty() ? Optional.empty() : Optional.of("password must have " + String.join(", ", missing));
    }

    public static boolean isValid(String password) {
        return check(password).isEmpty();
    }
}
