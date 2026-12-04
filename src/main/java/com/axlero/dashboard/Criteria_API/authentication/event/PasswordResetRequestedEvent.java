package com.axlero.dashboard.Criteria_API.authentication.event;

/**
 * Published inside the transaction that stores the token hash; the mail listener runs only after that commit.
 * It carries the RAW token, so toString is overridden to keep the token and the address out of any log line.
 */
public record PasswordResetRequestedEvent(String email, String displayName, String rawToken) {

    @Override
    public String toString() {
        return "PasswordResetRequestedEvent[<redacted>]";
    }
}
