package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.security.CustomUserDetails;
import com.ems.security.Role;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DisabledAiServiceTest {

    private final DisabledAiService service = new DisabledAiService();
    private final CustomUserDetails user = new CustomUserDetails(1L, "a@example.com", "x", Role.ADMIN, true);

    @Test
    void providerNoneReportsNotConfiguredWithoutFakeAnswers() {
        assertThat(service.provider()).isEqualTo("none");
        assertThat(service.ready()).isFalse();

        AiAskResponse r = service.ask(user, "How many employees are currently active?");
        assertThat(r.provider()).isEqualTo("none");
        assertThat(r.answer()).contains("not configured");
        assertThat(r.answer()).contains("EMS_AI_PROVIDER=internal");
        assertThat(r.answer()).contains("EMS_AI_PROVIDER=gemini");
        assertThat(r.answer()).contains("GEMINI_API_KEY");
        assertThat(r.sources()).isEmpty();
        assertThat(r.restricted()).isFalse();
    }

    @Test
    void neverReturnsInventedNumbers() {
        AiAskResponse r = service.ask(user, "How many employees are currently active?");
        assertThat(r.answer()).doesNotContainPattern("\\d+ employees are currently active");
    }
}
