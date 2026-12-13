package com.ems.ai.service;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

/**
 * Satisfies Spring AI {@code ChatClient.Builder} wiring when Gemini is selected but no API key
 * is configured. {@code GeminiAiService} checks readiness first and never calls this no-op;
 * it returns no content if invoked directly. No provider calls are made. No secrets.
 */
public class GeminiUnavailableChatModel implements ChatModel {

    @Override
    public ChatResponse call(Prompt prompt) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(""))));
    }
}
