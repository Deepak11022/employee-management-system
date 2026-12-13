package com.ems.ai.dto;

/** Provider status for the AI Assistant UI. Contains no secrets, tokens, or API keys. */
public record AiStatusResponse(
        String provider,
        boolean configured,
        boolean ready,
        String model,
        String message
) {
}
