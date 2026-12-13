package com.ems.ai.service;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeminiApiKeyConditionTest {

    private final GeminiApiKeyCondition condition = new GeminiApiKeyCondition();

    private ConditionContext contextWithProperty(String property, String key) {
        ConditionContext context = mock(ConditionContext.class);
        Environment environment = mock(Environment.class);
        when(context.getEnvironment()).thenReturn(environment);
        when(environment.getProperty(property)).thenReturn(key);
        return context;
    }

    @Test
    void matchesWhenNonBlankKey() {
        assertThat(condition.matches(contextWithProperty(GeminiApiKeyCondition.GEMINI_ENV, "secret-key"), null)).isTrue();
    }

    @Test
    void matchesLegacyAliasWhenPrimaryBlank() {
        ConditionContext context = contextWithProperty(GeminiApiKeyCondition.GEMINI_ENV, "");
        var env = context.getEnvironment();
        when(env.getProperty(GeminiApiKeyCondition.LEGACY_ENV)).thenReturn("legacy-key");
        assertThat(condition.matches(context, null)).isTrue();
    }

    @Test
    void noMatchWhenMissingKey() { assertThat(condition.matches(contextWithProperty(GeminiApiKeyCondition.GEMINI_ENV, ""), null)).isFalse(); }

    @Test
    void noMatchWhenBlankKey() { assertThat(condition.matches(contextWithProperty(GeminiApiKeyCondition.GEMINI_ENV, "   "), null)).isFalse(); }
}
