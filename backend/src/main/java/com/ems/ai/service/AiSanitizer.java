package com.ems.ai.service;

/** Strips obvious sensitive tokens from AI outputs / context. Defense in depth; we never select secrets anyway. */
public final class AiSanitizer {

    private AiSanitizer() {
    }

    public static String sanitize(String text) {
        if (text == null) return "";
        String out = text;
        // emails
        out = out.replaceAll("(?i)[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}", "[redacted-email]");
        // phone-like sequences
        out = out.replaceAll("\\+?\\d[\\d\\s\\-()]{7,}\\d", "[redacted-phone]");
        // JWT-like tokens
        out = out.replaceAll("eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]*", "[redacted-token]");
        // labeled secrets
        out = out.replaceAll("(?i)(password|secret|api[_-]?key|token)\\s*[:=]\\s*\\S+", "$1=[redacted]");
        return out;
    }
}
