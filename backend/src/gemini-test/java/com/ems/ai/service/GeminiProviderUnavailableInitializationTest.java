package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.security.CustomUserDetails;
import com.ems.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/** provider=gemini but no API key: app starts; safe configuration message; no secrets. */
@SpringBootTest(properties = {
        "ems.ai.provider=gemini",
        "GEMINI_API_KEY=",
        "SPRING_AI_GOOGLE_GENAI_API_KEY=",
        "spring.ai.model.chat=none"
})
@ActiveProfiles("test")
class GeminiProviderUnavailableInitializationTest {

    @Autowired ApplicationContext context;

    @Test
    void appStartsProviderGeminiWithoutKey() {
        assertThat(context.getBeansOfType(ChatModel.class).values())
                .allMatch(m -> m instanceof GeminiUnavailableChatModel);   // safe no-op satisfies wiring
        assertThat(context.getBeansOfType(ChatClient.Builder.class)).isNotEmpty();   // present but never called when not ready

        AiService aiService = context.getBean(AiService.class);
        assertThat(aiService).isInstanceOf(GeminiAiService.class);
        assertThat(aiService.provider()).isEqualTo("gemini");
        assertThat(aiService.ready()).isFalse();

        CustomUserDetails admin = new CustomUserDetails(1L, "a@example.com", "x", Role.ADMIN, true);
        AiAskResponse r = aiService.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("not ready").contains("GEMINI_API_KEY");
        assertThat(r.answer()).doesNotContain("AIza");
    }
}
