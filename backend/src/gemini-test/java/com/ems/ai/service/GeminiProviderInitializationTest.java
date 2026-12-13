package com.ems.ai.service;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gemini provider initialization with a (non-real) test key; no Gemini API calls are made.
 */
@SpringBootTest(properties = {
        "ems.ai.provider=gemini",
        "GEMINI_API_KEY=x",                     // no real Gemini verification
        "EMS_AI_GEMINI_MODEL=gemini-2.5-flash",
        "spring.ai.model.chat=none"
})
@ActiveProfiles("test")
class GeminiProviderInitializationTest {

    @Autowired ApplicationContext context;

    @Test
    void geminiProviderAndChatModelRegistered() {
        assertThat(context.getBeansOfType(ChatModel.class)).isNotEmpty();
        assertThat(context.getBeansOfType(ChatClient.Builder.class)).isNotEmpty();

        AiService aiService = context.getBean(AiService.class);
        assertThat(aiService).isInstanceOf(GeminiAiService.class);
        assertThat(aiService.provider()).isEqualTo("gemini");
        assertThat(aiService.ready()).isTrue();
        assertThat(aiService.model()).isEqualTo("gemini-2.5-flash");
    }
}
