package com.ems.auth.service;

/** Shared strong-password policy for registration. Does not log or retain passwords. */
public final class PasswordPolicy {

    private PasswordPolicy() { }

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 100;

    public static boolean isStrong(String password) {
        if (password == null) return false;
        int len = password.length();
        if (len < MIN_LENGTH || len > MAX_LENGTH) return false;
        boolean lower = false, upper = false, digit = false, special = false;
        for (int i = 0; i < len; i++) {
            char c = password.charAt(i);
            if (Character.isLowerCase(c)) lower = true;
            else if (Character.isUpperCase(c)) upper = true;
            else if (Character.isDigit(c)) digit = true;
            else special = true;
        }
        return lower && upper && digit && special;
    }

    public static String requirements() {
        return "At least 8 characters, with uppercase, lowercase, number, and special character.";
    }
}
