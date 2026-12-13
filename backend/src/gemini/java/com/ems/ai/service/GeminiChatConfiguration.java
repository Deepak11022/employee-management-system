package com.ems.ai.service;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.support.RetryTemplate;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.List;

/**
 * Registers a read-only Google GenAI {@link ChatModel} for EMS when {@code ems.ai.provider=gemini}.
 * Only compiled with the {@code gemini} Maven profile. The API key is read server-side from
 * configuration (environment); it is never logged, returned, or exposed to the frontend.
 * No tools are registered; the model cannot execute SQL or mutate data.
 */
@Configuration
@ConditionalOnClass({ChatClient.class, GoogleGenAiChatModel.class})
@ConditionalOnProperty(name = "ems.ai.provider", havingValue = "gemini")
public class GeminiChatConfiguration {

    private static final Logger log = LoggerFactory.getLogger(GeminiChatConfiguration.class);

    private static final List<Integer> RETRYABLE_STATUS_CODES = List.of(408, 429, 500, 502, 503, 504);

    @Bean
    @ConditionalOnMissingBean(ChatModel.class)
    public ChatModel emsGoogleGenAiChatModel(
            @Value("${spring.ai.google.genai.api-key:}") String springApiKey,
            @Value("${GEMINI_API_KEY:}") String geminiApiKey,
            @Value("${SPRING_AI_GOOGLE_GENAI_API_KEY:}") String legacyApiKey,
            @Value("${spring.ai.google.genai.chat.options.model:gemini-2.5-flash}") String model,
            @Value("${ems.ai.gemini.connect-timeout:10s}") Duration connectTimeout,
            @Value("${ems.ai.gemini.response-timeout:30s}") Duration responseTimeout,
            @Value("${ems.ai.gemini.max-response-tokens:800}") int maxResponseTokens,
            RetryTemplate retryTemplate,
            ToolCallingManager toolCallingManager,
            ObjectProvider<ObservationRegistry> observationRegistryProvider) {

        // Satisfy Spring AI's ChatClient.Builder requirement without registering a failing client;
        // GeminiAiService checks key presence + readiness and never calls this no-op.
        String resolvedApiKey = GeminiApiKeyCondition.firstNonBlank(springApiKey, geminiApiKey, legacyApiKey);
        if (resolvedApiKey == null) return new GeminiUnavailableChatModel();

        GoogleGenAiChatOptions.Builder options = GoogleGenAiChatOptions.builder()
                .model(model == null || model.isBlank() ? "gemini-2.5-flash" : model.trim())
                .temperature(0.1)
                .candidateCount(1)
                .internalToolExecutionEnabled(false)
                .googleSearchRetrieval(false);
        if (maxResponseTokens > 0) options.maxOutputTokens(maxResponseTokens);  // bounded output; 0 = provider default
        GoogleGenAiChatOptions builtOptions = options.build();

        Duration connect = safe(connectTimeout, Duration.ofSeconds(10));
        Duration response = safe(responseTimeout, Duration.ofSeconds(30));

        long totalMillis = clampToInt(connect.toMillis() + response.toMillis());
        HttpOptions httpOptions = HttpOptions.builder()
                .timeout((int) totalMillis)
                .retryOptions(HttpRetryOptions.builder()
                        .attempts(4)
                        .initialDelay(1.0)
                        .maxDelay(30.0)
                        .httpStatusCodes(RETRYABLE_STATUS_CODES)
                        .build())
                .build();

        Client client = Client.builder()
                .apiKey(resolvedApiKey)
                .httpOptions(httpOptions)
                .build();

        applyOkHttpTimeouts(client, connect, response);   // defensive; callTimeout above still applies

        return GoogleGenAiChatModel.builder()
                .genAiClient(client)
                .defaultOptions(builtOptions)
                .toolCallingManager(toolCallingManager)
                .retryTemplate(retryTemplate)
                .observationRegistry(observationRegistryProvider.getIfAvailable(() -> ObservationRegistry.NOOP))
                .build();
    }

    private static Duration safe(Duration d, Duration fallback) {
        return (d == null || d.isNegative() || d.isZero()) ? fallback : d;
    }

    private static int clampToInt(long v) { return (int) Math.max(1, Math.min(Integer.MAX_VALUE, v)); }

    /**
     * Spring AI 1.1.x / Google GenAI SDK 1.x expose only a total call timeout; additionally set
     * per-phase OkHttp timeouts when reachable. Any failure here leaves the total call timeout intact.
     */
    private static void applyOkHttpTimeouts(Client client, Duration connect, Duration response) {
        try {
            Field apiField = client.getClass().getDeclaredField("apiClient");
            apiField.setAccessible(true);
            Object apiClient = apiField.get(client);
            if (apiClient == null) return;
            Class<?> superclass = apiClient.getClass().getSuperclass();
            if (superclass == null) return;
            Field httpField = superclass.getDeclaredField("httpClient");
            httpField.setAccessible(true);
            okhttp3.OkHttpClient existing = (okhttp3.OkHttpClient) httpField.get(apiClient);
            if (existing == null) return;
            okhttp3.OkHttpClient rebuilt = existing.newBuilder()
                    .connectTimeout(connect)
                    .readTimeout(response)
                    .writeTimeout(response)
                    .callTimeout(connect.plus(response))
                    .build();
            httpField.set(apiClient, rebuilt);
        } catch (RuntimeException | ReflectiveOperationException e) {
            log.debug("Could not apply per-phase HTTP timeouts to Gemini client; total call timeout still applies. Reason: {}",
                    e.getClass().getSimpleName());
        }
    }
}

