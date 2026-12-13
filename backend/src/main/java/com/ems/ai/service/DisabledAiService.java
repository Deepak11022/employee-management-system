package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.security.CustomUserDetails;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Fallback when no AI provider is active (ems.ai.provider=none, unknown, or a provider
 * whose implementation is not available in this build). Never fabricates answers.
 */
@Service
@ConditionalOnProperty(name = "ems.ai.provider", havingValue = "none", matchIfMissing = true)
public class DisabledAiService implements AiService {

    @Override
    public AiAskResponse ask(CustomUserDetails user, String question) {
        return AiAskResponse.of(
                "The AI assistant is not configured. Set EMS_AI_PROVIDER=internal, or "
                        + "EMS_AI_PROVIDER=gemini + GEMINI_API_KEY and build with the 'gemini' Maven profile "
                        + "(production Docker images already include it). "
                        + "(Legacy property names: ems.ai.provider / SPRING_AI_GOOGLE_GENAI_API_KEY.)",
                provider(), java.util.List.of());
    }

    @Override
    public String provider() { return "none"; }

    @Override
    public boolean ready() { return false; }
}
