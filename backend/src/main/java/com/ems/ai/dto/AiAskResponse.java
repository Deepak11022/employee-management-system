package com.ems.ai.dto;

import java.time.Instant;
import java.util.List;

public record AiAskResponse(
        String answer,
        String provider,
        Instant generatedAt,
        List<String> sources,
        boolean restricted
) {

    public static AiAskResponse of(String answer, String provider, List<String> sources) {
        return new AiAskResponse(answer, provider, Instant.now(), sources == null ? List.of() : sources, false);
    }

    public static AiAskResponse restricted(String answer, String provider) {
        return new AiAskResponse(answer, provider, Instant.now(), List.of(), true);
    }
}
