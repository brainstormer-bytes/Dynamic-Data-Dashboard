package com.axlero.dashboard.Criteria_API.validation;

/**
 * "Plain text" for names, labels and filter values that end up in the database and in JSON: not blank, length-limited,
 * no control characters (so no line breaks or NUL) and no angle brackets (nothing that looks like markup).
 * Quotes, apostrophes, ampersands and unicode letters are fine: values are always bound as parameters.
 */
public final class PlainText {

    private PlainText() {
    }

    public static boolean isValid(String text, int maxLength) {
        if (text == null || text.isBlank() || text.length() > maxLength) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isISOControl(c) || c == '<' || c == '>') {
                return false;
            }
        }
        return true;
    }
}
