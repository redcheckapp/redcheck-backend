package com.redcheck.backend.util;

// Password length rules shared by registration, password change and reset.
public final class PasswordRules {

    public static final int MIN_LENGTH = 8;

    // BCrypt only uses the first 72 bytes: a longer password would be cut
    // silently, so it's refused instead.
    public static final int MAX_LENGTH = 72;

    private PasswordRules() {
    }

    public static boolean hasValidLength(String password) {
        return password != null && password.length() >= MIN_LENGTH && password.length() <= MAX_LENGTH;
    }
}
