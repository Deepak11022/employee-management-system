package com.ems.ai.service;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Matches only when a non-blank Gemini API key is configured. Never logs or exposes the key. */
public class GeminiApiKeyCondition implements Condition {

    static final String SPRING_PROPERTY = "spring.ai.google.genai.api-key";
    static final String GEMINI_ENV = "GEMINI_API_KEY";
    static final String LEGACY_ENV = "SPRING_AI_GOOGLE_GENAI_API_KEY";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return resolveApiKey(context) != null;
    }

    /** First non-blank key among accepted sources, or null. Never logged. */
    static String resolveApiKey(ConditionContext context) {
        if (context == null || context.getEnvironment() == null) return null;
        var env = context.getEnvironment();
        return firstNonBlank(
                env.getProperty(GEMINI_ENV),
                env.getProperty(LEGACY_ENV),
                env.getProperty(SPRING_PROPERTY));
    }

    static String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }
}
