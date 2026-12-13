package com.ems.ai.service;

import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.retry.support.RetryTemplate;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** ChatModel construction wiring (no real Gemini API calls). */
class GeminiChatConfigurationTest {

    @Test
    @SuppressWarnings("unchecked")
    void buildsGoogleGenAiChatModelWithTimeoutsAndNoTools() {
        GeminiChatConfiguration configuration = new GeminiChatConfiguration();
        ToolCallingManager toolCallingManager = mock(ToolCallingManager.class);
        ObjectProvider<ObservationRegistry> observationRegistryProvider = mock(ObjectProvider.class);

        var chatModel = configuration.emsGoogleGenAiChatModel(
                "test-api-key",                     // test key; no real Gemini verification
                null,
                null,
                "gemini-2.5-flash",
                Duration.ofSeconds(10),
                Duration.ofSeconds(30),
                800,
                new RetryTemplate(),
                toolCallingManager,
                observationRegistryProvider);

        assertThat(chatModel).isNotNull();
        assertThat(chatModel.getDefaultOptions().getModel()).isEqualTo("gemini-2.5-flash");
        var defaults = (org.springframework.ai.google.genai.GoogleGenAiChatOptions) chatModel.getDefaultOptions();
        assertThat(defaults.getMaxOutputTokens()).isEqualTo(800);
    }

    @Test
    @SuppressWarnings("unchecked")
    void appliesDefensivePerPhaseTimeoutsWhenSdkFieldsAreReachable() throws Exception {
        GeminiChatConfiguration configuration = new GeminiChatConfiguration();
        var chatModel = configuration.emsGoogleGenAiChatModel(
                "test-api-key", null, null, "gemini-2.5-flash",
                java.time.Duration.ofSeconds(10), java.time.Duration.ofSeconds(30), 800,
                new RetryTemplate(), mock(ToolCallingManager.class), mock(ObjectProvider.class));

        var genAiClientField = chatModel.getClass().getDeclaredField("genAiClient");
        genAiClientField.setAccessible(true);
        Object genAiClient = genAiClientField.get(chatModel);
        var apiField = genAiClient.getClass().getDeclaredField("apiClient");
        apiField.setAccessible(true);
        Object apiClient = apiField.get(genAiClient);
        var httpField = apiClient.getClass().getSuperclass().getDeclaredField("httpClient");
        httpField.setAccessible(true);
        okhttp3.OkHttpClient httpClient = (okhttp3.OkHttpClient) httpField.get(apiClient);

        assertThat(httpClient.callTimeoutMillis()).isEqualTo(40_000);
        assertThat(httpClient.connectTimeoutMillis()).isEqualTo(10_000);
        assertThat(httpClient.readTimeoutMillis()).isEqualTo(30_000);
        assertThat(httpClient.writeTimeoutMillis()).isEqualTo(30_000);
    }
}
